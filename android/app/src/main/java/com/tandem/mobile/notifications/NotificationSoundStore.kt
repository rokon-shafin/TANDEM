package com.tandem.mobile.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

enum class NotificationSoundChoice(val label: String, val rawId: Int? = null, val synth: AlarmTone? = null) {
    BELL("Bell", com.tandem.mobile.R.raw.notice_bell),
    DROPLET("Droplet", com.tandem.mobile.R.raw.notice_droplet),
    SPARK("Spark", com.tandem.mobile.R.raw.notice_spark),
    PULSE("Pulse", com.tandem.mobile.R.raw.notice_pulse),
    CHIME("Chime", com.tandem.mobile.R.raw.notice_chime),
    WHISTLE("Whistle", com.tandem.mobile.R.raw.notice_whistle),
    ALARM_BEEP("Alarm beep", synth = AlarmTone.BEEP_TRIPLE),
    ALARM_SIREN("Rising siren", synth = AlarmTone.RISING_SIREN),
    ALARM_BELL("Bell toll", synth = AlarmTone.BELL_TOLL),
    ALARM_PULSE("Digital pulse", synth = AlarmTone.DIGITAL_PULSE),
    SILENT("Silent"), CUSTOM("Custom audio")
}

data class NotificationSoundSelection(val choice: NotificationSoundChoice, val name: String, val path: String? = null)

/** Ordinary notification sound preferences; kept independent from the Focus completion alarm. */
object NotificationSoundStore {
    private const val PREFS = "tandem_notification_sound_v1"
    private const val MAX_BYTES = 20L * 1024 * 1024

    fun read(context: Context): NotificationSoundSelection {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val choice = runCatching { NotificationSoundChoice.valueOf(prefs.getString("choice", "CHIME") ?: "CHIME") }
            .getOrDefault(NotificationSoundChoice.CHIME)
        val path = prefs.getString("path", null)?.takeIf { File(it).isFile }
        if (choice == NotificationSoundChoice.CUSTOM && path == null) {
            select(context, NotificationSoundChoice.CHIME)
            return NotificationSoundSelection(NotificationSoundChoice.CHIME, NotificationSoundChoice.CHIME.label)
        }
        return NotificationSoundSelection(choice, prefs.getString("name", choice.label) ?: choice.label, path)
    }

    fun select(context: Context, choice: NotificationSoundChoice) {
        require(choice != NotificationSoundChoice.CUSTOM)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString("path", null)?.let { File(it).delete() }
        check(prefs.edit().putString("choice", choice.name).putString("name", choice.label).remove("path").commit())
    }

    fun import(context: Context, uri: Uri): NotificationSoundSelection {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.take(120) ?: "Custom notification sound"
        val dir = File(context.filesDir, "notification-sounds").apply { mkdirs() }
        val target = File(dir, "notification-${System.currentTimeMillis()}.audio")
        var size = 0L
        try {
            resolver.openInputStream(uri)?.use { input -> target.outputStream().use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    size += count
                    require(size <= MAX_BYTES) { "Choose an audio file smaller than 20 MB." }
                    output.write(buffer, 0, count)
                }
            } } ?: error("The selected audio file could not be opened.")
            val metadata = MediaMetadataRetriever()
            try {
                metadata.setDataSource(target.absolutePath)
                require(!metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION).isNullOrBlank()) { "This audio file is not supported." }
            } finally { metadata.release() }
        } catch (failure: Exception) {
            target.delete()
            throw IllegalArgumentException("This audio file is unsupported or damaged.", failure)
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val oldPath = prefs.getString("path", null)
        check(prefs.edit().putString("choice", NotificationSoundChoice.CUSTOM.name).putString("name", name).putString("path", target.absolutePath).commit()) {
            target.delete(); "Notification sound preference could not be saved."
        }
        oldPath?.takeIf { it != target.absolutePath }?.let { File(it).delete() }
        return NotificationSoundSelection(NotificationSoundChoice.CUSTOM, name, target.absolutePath)
    }

    fun uri(context: Context, selection: NotificationSoundSelection): Uri? = when (selection.choice) {
        NotificationSoundChoice.SILENT -> null
        NotificationSoundChoice.CUSTOM -> selection.path?.takeIf { File(it).isFile }?.let { path ->
            runCatching {
                val contentUri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.notification-sounds", File(path))
                listOf("com.android.systemui", "android").forEach { target ->
                    runCatching { context.grantUriPermission(target, contentUri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                }
                contentUri
            }.getOrNull()
        }
        else -> selection.choice.rawId?.let { Uri.parse("android.resource://${context.packageName}/$it") }
    }

    fun channelId(context: Context): String {
        val selection = read(context)
        if (selection.choice == NotificationSoundChoice.CUSTOM) {
            val key = selection.path?.let { File(it).nameWithoutExtension }?.replace(Regex("[^A-Za-z0-9_]"), "_") ?: "missing"
            return channelIdForCustom(key)
        }
        return channelIdFor(selection.choice)
    }

    internal fun channelIdFor(choice: NotificationSoundChoice): String = "tandem_updates_v2_${if (choice == NotificationSoundChoice.CUSTOM) "custom" else choice.name.lowercase()}"
    internal fun channelIdForCustom(fileKey: String): String = "tandem_updates_v2_custom_${fileKey.replace(Regex("[^A-Za-z0-9_]"), "_").take(48)}"

    fun createPlayer(context: Context, selection: NotificationSoundSelection): MediaPlayer {
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        selection.choice.rawId?.let { rawId ->
            return MediaPlayer.create(context, rawId, attributes, 0)
                ?: throw IllegalStateException("The built-in notification sound could not be prepared.")
        }
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(attributes)
            when (selection.choice) {
                NotificationSoundChoice.SILENT -> error("Silent mode has no audio preview.")
                NotificationSoundChoice.CUSTOM -> player.setDataSource(requireNotNull(selection.path).also { require(File(it).isFile) })
                else -> error("Unexpected built-in sound path.")
            }
            player.prepare()
            return player
        } catch (failure: Exception) { player.release(); throw failure }
    }
}
