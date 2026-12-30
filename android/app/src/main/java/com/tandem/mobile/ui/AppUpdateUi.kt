package com.tandem.mobile.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tandem.mobile.data.AdminUpdateStatusDto
import com.tandem.mobile.data.UpdateMetadataDto
import com.tandem.mobile.data.WorkspaceRepository
import com.tandem.mobile.update.AppUpdateDownloader
import com.tandem.mobile.update.AppUpdateStore
import com.tandem.mobile.update.ROLE_MASTER_ADMIN
import com.tandem.mobile.update.UpdateOffer
import com.tandem.mobile.update.adminOffer
import com.tandem.mobile.update.badgeVisible
import com.tandem.mobile.update.isTrustedUpdate
import com.tandem.mobile.update.memberOffer
import com.tandem.mobile.update.offerVersionCode
import com.tandem.mobile.update.AppUpdateNotifier
import com.tandem.mobile.update.shouldNotifyOnce
import com.tandem.mobile.update.shouldShowPopupOnce
import com.tandem.mobile.update.updateSizeLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Staged auto-update state for the signed-in account.
 *
 * Members only ever hold an [UpdateOffer.Approved] (the server sends them
 * nothing else); the Master Admin additionally sees pending/held builds.
 * Checks run on app open (when auto-check is on), from Settings manually,
 * and daily in the background for the notification. Nothing downloads or
 * installs without an explicit tap, and Android's own installer confirms.
 */
class AppUpdateController(
    context: Context,
    private val repository: WorkspaceRepository,
    private val scope: CoroutineScope,
    val accountId: Long,
    val role: String
) {
    private val appContext = context.applicationContext
    private val store = AppUpdateStore(appContext)

    val isAdmin: Boolean get() = role == ROLE_MASTER_ADMIN
    val currentVersionCode: Long = AppUpdateDownloader.currentVersionCode(appContext)
    val currentVersionName: String = AppUpdateDownloader.currentVersionName(appContext)

    var offer by mutableStateOf<UpdateOffer>(
        store.cachedOffer(accountId, role, currentVersionCode)
    )
        private set
    var adminStatus by mutableStateOf<AdminUpdateStatusDto?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    var checkedOnce by mutableStateOf(false)
        private set
    var dialogVisible by mutableStateOf(false)
        private set
    var downloading by mutableStateOf(false)
        private set
    /** 0f..1f, or -1f while the total size is unknown. */
    var downloadProgress by mutableStateOf(0f)
        private set
    var busyAction by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var autoCheck by mutableStateOf(store.autoCheckEnabled)
        private set

    private var downloadJob: Job? = null

    val badge: Boolean get() = badgeVisible(offer)

    fun updateAutoCheck(enabled: Boolean) {
        autoCheck = enabled
        store.autoCheckEnabled = enabled
    }

    /** App-open check: respects the auto-check toggle and Later snooze. */
    fun checkOnOpen() {
        if (!autoCheck) return
        check(manual = false)
    }

    /** Settings "Check for updates": always runs, always reports back. */
    fun checkManually() = check(manual = true)

    /** Notification tap: check, then show the dialog for any offer. */
    fun checkAndShow() = check(manual = true, forceDialog = true)

    private fun check(manual: Boolean, forceDialog: Boolean = false) {
        if (checking) return
        checking = true
        if (manual) {
            message = null
            error = null
        }
        scope.launch {
            try {
                val resolved = resolveOffer(refreshAdmin = manual)
                offer = resolved
                store.cacheOffer(accountId, resolved)
                checkedOnce = true
                val snooze = store.snooze(accountId)
                // System notification once per version, as soon as the
                // approved build is discovered (not only on the daily
                // background check). The popup below is separate.
                offerVersionCode(resolved)?.let { code ->
                    if (shouldNotifyOnce(resolved, store.lastNotifiedVersion(accountId, resolved)) &&
                        AppUpdateNotifier.notify(appContext, resolved)
                    ) {
                        store.markNotified(accountId, code, resolved)
                    }
                }
                if ((forceDialog || manual) && resolved != UpdateOffer.None &&
                    resolved !is UpdateOffer.Held
                ) {
                    // Explicit user action: always show. This also counts
                    // as the one popup for this version.
                    dialogVisible = true
                    offerVersionCode(resolved)?.let { store.markPopupShown(accountId, it, resolved) }
                } else if (shouldShowPopupOnce(
                        resolved, store.lastPopupVersion(accountId, resolved),
                        snooze?.first, snooze?.second ?: 0L,
                        System.currentTimeMillis()
                    )
                ) {
                    dialogVisible = true
                    offerVersionCode(resolved)?.let { store.markPopupShown(accountId, it, resolved) }
                } else if (manual) {
                    message = when (resolved) {
                        is UpdateOffer.Approved, is UpdateOffer.PendingApproval ->
                            "An update is ready below."
                        is UpdateOffer.Held ->
                            "Version ${resolved.update.versionName ?: resolved.update.versionCode} " +
                                "is held. Members will not be offered it."
                        UpdateOffer.None ->
                            if (isAdmin && adminStatus?.fetchError != null) {
                                adminStatus?.fetchError
                            } else "You're up to date."
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (manual) {
                    error = "Could not check for updates. Check your connection and try again."
                }
            } finally {
                checking = false
            }
        }
    }

    private suspend fun resolveOffer(refreshAdmin: Boolean): UpdateOffer {
        if (isAdmin) {
            val status = repository.adminAppUpdateStatus(refresh = refreshAdmin)
            adminStatus = status
            val admin = adminOffer(status, role, currentVersionCode)
            if (admin != UpdateOffer.None) return admin
            // Nothing pending/held: the admin is also a user of the approved
            // build (e.g. approved from another phone, not yet installed).
            return memberOffer(repository.appUpdateCheck(currentVersionCode), currentVersionCode)
        }
        return memberOffer(repository.appUpdateCheck(currentVersionCode), currentVersionCode)
    }

    fun dismissDialogLater() {
        dialogVisible = false
        offerVersionCode(offer)?.let { code ->
            store.snoozeLater(accountId, code, System.currentTimeMillis())
        }
    }

    fun showDialog() {
        if (offer != UpdateOffer.None) dialogVisible = true
    }

    fun hideDialog() {
        dialogVisible = false
    }

    /**
     * Downloads the offered build and opens Android's installer. When the
     * one-time "Install unknown apps" permission is missing, sends the user
     * to that system screen first and explains; tapping again continues.
     */
    fun downloadAndInstall(update: UpdateMetadataDto) {
        if (downloading || !isTrustedUpdate(update)) return
        if (!AppUpdateDownloader.canRequestInstall(appContext)) {
            error = "One-time step: allow \"Install unknown apps\" for TANDEM, " +
                "then come back and tap Update again."
            runCatching {
                appContext.startActivity(
                    AppUpdateDownloader.unknownAppsSettingsIntent(appContext)
                )
            }
            return
        }
        downloading = true
        downloadProgress = 0f
        error = null
        message = null
        downloadJob = scope.launch {
            try {
                val apk = AppUpdateDownloader.download(appContext, update) { progress ->
                    downloadProgress = progress
                }
                val installError = AppUpdateDownloader.verifyAndInstall(appContext, apk, update)
                if (installError != null) {
                    error = installError
                } else {
                    message = "Android is asking to confirm the install. " +
                        "Your data and login are kept."
                    dialogVisible = false
                }
            } catch (cancelled: CancellationException) {
                message = "Download cancelled."
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: "Download failed. Try again."
            } finally {
                downloading = false
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    /** Master Admin: approve the reviewed build for all users. */
    fun approve(update: UpdateMetadataDto) = adminAction("approve") {
        repository.approveAppUpdate(update.versionCode)
    }

    /** Master Admin: hold/reject the build; members never see it. */
    fun hold(update: UpdateMetadataDto) = adminAction("hold") {
        repository.holdAppUpdate(update.versionCode)
    }

    private fun adminAction(action: String, call: suspend () -> AdminUpdateStatusDto) {
        if (!isAdmin || busyAction != null) return
        busyAction = action
        error = null
        message = null
        scope.launch {
            try {
                val status = call()
                adminStatus = status
                val resolved = adminOffer(status, role, currentVersionCode)
                    .takeIf { it != UpdateOffer.None }
                    ?: memberOffer(
                        repository.appUpdateCheck(currentVersionCode), currentVersionCode
                    )
                offer = resolved
                store.cacheOffer(accountId, resolved)
                dialogVisible = false
                message = if (action == "approve") {
                    "Approved for all users. Each member still chooses when to install."
                } else {
                    "Held. Members will not be offered this version."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: retrofit2.HttpException) {
                error = when (failure.code()) {
                    409 -> "A newer build was published since you checked. " +
                        "Check again and review the new build first."
                    403 -> "Only the Master Admin can do that."
                    else -> "That did not go through (${failure.code()}). Try again."
                }
            } catch (failure: Exception) {
                error = "That did not go through. Check your connection and try again."
            } finally {
                busyAction = null
            }
        }
    }
}

/** Update dialog shown on app open / from Settings / from the notification. */
@Composable
fun AppUpdateDialog(controller: AppUpdateController) {
    if (!controller.dialogVisible) return
    val offer = controller.offer
    if (offer == UpdateOffer.None) return
    val update = when (offer) {
        is UpdateOffer.Approved -> offer.update
        is UpdateOffer.PendingApproval -> offer.update
        is UpdateOffer.Held -> offer.update
        UpdateOffer.None -> return
    }
    val adminPending = offer is UpdateOffer.PendingApproval
    val alreadyInstalled = update.versionCode <= controller.currentVersionCode
    AlertDialog(
        onDismissRequest = { if (!controller.downloading) controller.dismissDialogLater() },
        icon = { Icon(Icons.Default.SystemUpdate, contentDescription = null) },
        title = {
            Text(
                when {
                    adminPending -> "New version to check"
                    offer is UpdateOffer.Held -> "Version held"
                    else -> "New version available"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when {
                        adminPending ->
                            "Version ${update.versionName ?: update.versionCode} is ready — and " +
                                "only you can see it. Install it, check everything works, then " +
                                "approve it for all users. Members see nothing until you approve."
                        offer is UpdateOffer.Held ->
                            "Version ${update.versionName ?: update.versionCode} is held. " +
                                "Members will not be offered it."
                        else ->
                            "A newer TANDEM is ready — checked and approved by your Master Admin. " +
                                "Update now, or keep using this version and update whenever you like."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "You have ${controller.currentVersionName} (build ${controller.currentVersionCode})" +
                        "  →  ${update.versionName ?: update.versionCode} (build ${update.versionCode})" +
                        updateSizeLabel(update.sizeBytes).takeIf { it.isNotBlank() }
                            ?.let { " · $it download" }.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                update.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                    Text("What's new", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text(notes, style = MaterialTheme.typography.bodySmall)
                }
                if (controller.downloading) {
                    if (controller.downloadProgress >= 0f) {
                        LinearProgressIndicator(
                            progress = { controller.downloadProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "Downloading… ${(controller.downloadProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("Downloading…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                controller.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (!adminPending && offer !is UpdateOffer.Held) {
                    Text(
                        "You choose when — nothing installs by itself.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (controller.downloading) {
                    OutlinedButton(onClick = { controller.cancelDownload() }) { Text("Cancel download") }
                } else if (adminPending) {
                    if (!alreadyInstalled) {
                        OutlinedButton(onClick = { controller.downloadAndInstall(update) }) {
                            Text("Install & check")
                        }
                    }
                    Button(
                        onClick = { controller.approve(update) },
                        enabled = controller.busyAction == null
                    ) { Text("Approve for all") }
                } else if (offer is UpdateOffer.Held) {
                    Button(
                        onClick = { controller.approve(update) },
                        enabled = controller.busyAction == null
                    ) { Text("Approve anyway") }
                } else {
                    Button(onClick = { controller.downloadAndInstall(update) }) { Text("Update now") }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (adminPending && !controller.downloading) {
                    TextButton(
                        onClick = { controller.hold(update) },
                        enabled = controller.busyAction == null
                    ) { Text("Hold") }
                }
                TextButton(
                    onClick = { controller.dismissDialogLater() },
                    enabled = !controller.downloading
                ) { Text("Later") }
            }
        }
    )
}

/** Settings → App updates section (member and Master Admin variants). */
@Composable
fun AppUpdateSettingsSection(controller: AppUpdateController) {
    val offer = controller.offer
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.SystemUpdate, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("App updates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Current version ${controller.currentVersionName} · build ${controller.currentVersionCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (controller.badge) {
                    Text(
                        "Update ready",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            when (offer) {
                is UpdateOffer.Approved -> {
                    Text(
                        "Version ${offer.update.versionName ?: offer.update.versionCode} is available" +
                            updateSizeLabel(offer.update.sizeBytes).takeIf { it.isNotBlank() }
                                ?.let { " · $it" }.orEmpty() +
                            ". Approved by your Master Admin — install whenever you like.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    offer.update.notes?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                    if (controller.downloading) {
                        DownloadProgress(controller)
                    } else {
                        Button(
                            onClick = { controller.downloadAndInstall(offer.update) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Update now") }
                    }
                }
                is UpdateOffer.PendingApproval -> {
                    Text(
                        "Pending your approval. Version " +
                            "${offer.update.versionName ?: offer.update.versionCode} " +
                            "(build ${offer.update.versionCode}) is published and visible only to you. " +
                            "Install & check it, then approve it for everyone — or hold it and " +
                            "members never see this build.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    offer.update.notes?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                    controller.adminStatus?.approved?.let { approved ->
                        Text(
                            "Members are on the approved version " +
                                "${approved.versionName ?: approved.versionCode} " +
                                "(build ${approved.versionCode}) — nothing new is shown to them yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (controller.downloading) {
                        DownloadProgress(controller)
                    } else {
                        if (offer.update.versionCode > controller.currentVersionCode) {
                            OutlinedButton(
                                onClick = { controller.downloadAndInstall(offer.update) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Install & check myself") }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.CheckCircle, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "You are running this build. Check it, then approve or hold.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Button(
                            onClick = { controller.approve(offer.update) },
                            enabled = controller.busyAction == null,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Approve for all users") }
                        OutlinedButton(
                            onClick = { controller.hold(offer.update) },
                            enabled = controller.busyAction == null,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Hold / reject this version") }
                        Text(
                            "Approving only makes the update available. Each member still chooses when to install.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is UpdateOffer.Held -> {
                    Text(
                        "Version ${offer.update.versionName ?: offer.update.versionCode} is held. " +
                            "Members will not be offered it. Your next published build starts the check again.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(
                        onClick = { controller.approve(offer.update) },
                        enabled = controller.busyAction == null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Approve this version anyway") }
                }
                UpdateOffer.None -> {
                    if (controller.checkedOnce && controller.adminStatus?.fetchError == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.CheckCircle, contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Up to date", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (controller.isAdmin) {
                        controller.adminStatus?.approved?.let { approved ->
                            Text(
                                "Approved for all users: ${approved.versionName ?: approved.versionCode} " +
                                    "(build ${approved.versionCode}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            controller.message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            controller.error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (controller.isAdmin) {
                controller.adminStatus?.fetchError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }

            OutlinedButton(
                onClick = { controller.checkManually() },
                enabled = !controller.checking && !controller.downloading,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (controller.checking) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Checking…")
                } else {
                    Text("Check for updates")
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Check automatically", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        "On app open and once a day. Never downloads or installs by itself.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = controller.autoCheck, onCheckedChange = { controller.updateAutoCheck(it) })
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun DownloadProgress(controller: AppUpdateController) {
    if (controller.downloadProgress >= 0f) {
        LinearProgressIndicator(
            progress = { controller.downloadProgress },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Downloading… ${(controller.downloadProgress * 100).toInt()}%",
            style = MaterialTheme.typography.bodySmall
        )
    } else {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text("Downloading…", style = MaterialTheme.typography.bodySmall)
    }
    OutlinedButton(
        onClick = { controller.cancelDownload() },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Cancel download") }
}
