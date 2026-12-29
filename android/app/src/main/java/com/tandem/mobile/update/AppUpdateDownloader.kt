package com.tandem.mobile.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.tandem.mobile.data.UpdateMetadataDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Downloads an approved (member) or pending-check (Master Admin) APK and
 * hands it to Android's installer. Nothing here is silent or forced:
 * downloading only starts from an explicit tap, the SHA-256 from the server
 * metadata is verified before install, the APK's package and version code
 * must match this app and the offered build, and Android shows its own
 * final install confirmation.
 */
object AppUpdateDownloader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true) // github.com release download -> signed asset host
        .build()

    fun currentVersionCode(context: Context): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION") info.versionCode.toLong()
        }
    }

    fun currentVersionName(context: Context): String =
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "1.0.0"

    /** True when Android will let TANDEM ask to install the downloaded APK. */
    fun canRequestInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** One-time system screen: "Allow TANDEM to install unknown apps". */
    fun unknownAppsSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:" + context.packageName)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Downloads [update] with progress (0f..1f, or -1f when the size is
     * unknown), verifying size and SHA-256. Cancelling the coroutine cancels
     * the HTTP call and deletes the partial file.
     */
    suspend fun download(
        context: Context,
        update: UpdateMetadataDto,
        onProgress: (Float) -> Unit
    ): File {
        require(isTrustedUpdate(update)) { "This update did not come from the trusted release." }
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "TANDEM-" + update.versionCode + ".apk")
        val partial = File(dir, "TANDEM-" + update.versionCode + ".apk.part")
        // A verified copy from an earlier attempt can be reused.
        if (target.isFile && sha256Hex(target) == update.sha256?.lowercase()) {
            onProgress(1f)
            return target
        }
        val request = Request.Builder().url(update.apkUrl!!)
            .header("User-Agent", "TANDEM-Android")
            .build()
        val call = client.newCall(request)
        try {
            withContext(Dispatchers.IO) {
                val response = call.execute()
                response.use {
                    if (!it.isSuccessful) {
                        throw IOException("Download failed (HTTP " + it.code + "). Try again.")
                    }
                    val body = it.body ?: throw IOException("Download was empty. Try again.")
                    val total = if (update.sizeBytes > 0) update.sizeBytes else body.contentLength()
                    var done = 0L
                    body.byteStream().use { input ->
                        partial.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                done += read
                                if (done > MAX_APK_BYTES) {
                                    throw IOException("Download was larger than expected and was stopped.")
                                }
                                onProgress(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f)
                            }
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            call.cancel()
            partial.delete()
            throw cancelled
        } catch (failure: Exception) {
            partial.delete()
            throw failure
        }
        if (update.sizeBytes > 0 && partial.length() != update.sizeBytes) {
            partial.delete()
            throw IOException("Download was incomplete. Check your connection and try again.")
        }
        val actual = sha256Hex(partial)
        if (actual != update.sha256?.lowercase()) {
            partial.delete()
            throw IOException("Downloaded file did not match its checksum, so it was deleted. Try again.")
        }
        if (target.exists()) target.delete()
        if (!partial.renameTo(target)) {
            partial.copyTo(target, overwrite = true)
            partial.delete()
        }
        onProgress(1f)
        return target
    }

    /**
     * Verifies the downloaded APK really is this app at the offered version,
     * then opens Android's install confirmation. Returns an error message
     * instead of launching anything when verification fails.
     */
    fun verifyAndInstall(context: Context, apk: File, update: UpdateMetadataDto): String? {
        val archive = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
            ?: return "The downloaded file is not a valid TANDEM update, so it was not installed."
        if (archive.packageName != context.packageName) {
            return "The downloaded file is for a different app, so it was not installed."
        }
        val archiveCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archive.longVersionCode
        } else {
            @Suppress("DEPRECATION") archive.versionCode.toLong()
        }
        if (archiveCode != update.versionCode) {
            return "The downloaded file is version $archiveCode, not the offered " +
                update.versionCode + ", so it was not installed."
        }
        if (archiveCode <= currentVersionCode(context)) {
            return "That version is not newer than the installed app."
        }
        val uri = FileProvider.getUriForFile(
            context, context.packageName + ".updates", apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            null
        }.getOrElse {
            "Android could not open the installer. Allow \"Install unknown apps\" for TANDEM and try again."
        }
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private const val MAX_APK_BYTES: Long = 200L * 1024L * 1024L
}
