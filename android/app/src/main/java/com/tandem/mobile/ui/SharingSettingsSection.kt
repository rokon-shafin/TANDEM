package com.tandem.mobile.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tandem.mobile.sharing.LocationSharingService
import com.tandem.mobile.sharing.ScreenTimeUploadWorker
import com.tandem.mobile.sharing.SharingPermissions
import com.tandem.mobile.sharing.SharingStore

/**
 * Keeps device-side sharing in step with the server consent: mirrors it into
 * [SharingStore] (bound to the account), starts the visible location service
 * when consent and permission both hold, stops it the moment consent goes
 * off, and schedules or cancels the screen-time upload worker.
 */
@Composable
internal fun SharingConsentSync(state: AppState) {
    val context = LocalContext.current
    val me = state.sharingMe
    val accountId = state.accountId
    LaunchedEffect(state.signedIn, accountId, me?.userId, me?.consent?.locationEnabled, me?.consent?.screenTimeEnabled) {
        if (!state.signedIn || accountId == null) {
            LocationSharingService.stop(context)
            ScreenTimeUploadWorker.cancel(context)
            SharingStore(context).clear()
            return@LaunchedEffect
        }
        if (me == null || me.userId != accountId) {
            // A different account signed in: never keep the previous
            // account's location service running while consent reloads.
            if (SharingStore(context).snapshot().accountId != accountId) {
                LocationSharingService.stop(context)
            }
            return@LaunchedEffect
        }
        val consent = me.safeConsent()
        SharingStore(context).bind(accountId, consent.locationEnabled, consent.screenTimeEnabled)
        if (consent.locationEnabled) {
            if (SharingPermissions.hasForegroundLocation(context) &&
                !LocationSharingService.start(context, accountId)
            ) {
                // Android refused the start (background restrictions); the
                // Location screen retries on resume and tells the user.
                android.util.Log.w("TandemSharing", "location_start_refused_in_sync")
            }
        } else {
            LocationSharingService.stop(context)
        }
        if (consent.screenTimeEnabled) {
            ScreenTimeUploadWorker.enqueuePeriodic(context)
        } else {
            ScreenTimeUploadWorker.cancel(context)
        }
    }
}

/** "Who can see me" rows for one sharing type, from GET sharing/me. */
@Composable
internal fun WhoCanSeeMe(state: AppState, type: String) {
    val viewers = state.sharingMe?.safeViewers()
        ?.filter { type in it.safeTypes() }
        .orEmpty()
    val spacing = LocalTandemSpacing.current
    TandemPanel(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "WHO CAN SEE ME",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (viewers.isEmpty()) {
                Text(
                    "Nobody right now. The admin chooses who may view each member, " +
                        "and only while your sharing switch is on.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                viewers.forEach { viewer ->
                    Row(
                        Modifier.heightIn(min = spacing.minTouchTarget),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            Modifier.size(spacing.iconTile)
                                .clip(RoundedCornerShape(TandemRadii.iconTile))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                markerInitials(viewer.safeName()),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            viewer.safeName(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SharingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    iconTint: Color? = null,
    iconContainer: Color? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    TandemPanel(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = LocalTandemSpacing.current.minTouchTarget)
                .padding(LocalTandemSpacing.current.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (iconTint != null && iconContainer != null) {
                TandemIconTile(
                    icon,
                    tint = iconTint,
                    containerColor = iconContainer,
                    size = LocalTandemSpacing.current.iconTile
                )
            } else {
                TandemIconTile(icon, size = LocalTandemSpacing.current.iconTile)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
    }
}

/**
 * Settings "Sharing & privacy": the two opt-in switches. Turning location on
 * asks for Android permission first; turning either off pauses sharing
 * immediately (service/worker stop via [SharingConsentSync]).
 */
@Composable
internal fun SharingSettingsSection(state: AppState, vm: AppViewModel) {
    val context = LocalContext.current
    val tokens = rememberTandemSurfaceTokens()
    val me = state.sharingMe
    val consent = me?.safeConsent()
    var message by remember { mutableStateOf<String?>(null) }
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            message = null
            vm.setSharingConsent(
                locationEnabled = true,
                screenTimeEnabled = consent?.screenTimeEnabled == true
            )
        } else {
            message = "Location permission was not granted, so location sharing stays off. " +
                "You can turn it on any time from the Location screen."
        }
    }

    TandemSectionHeader(
        title = "Sharing & privacy",
        subtitle = "Opt-in only. Pause any time; nobody can keep tracking you."
    )
    if (me == null) {
        TandemPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Sharing choices could not be loaded yet.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(
                        onClick = { vm.refreshSharingMe() },
                        modifier = Modifier.heightIn(min = LocalTandemSpacing.current.minTouchTarget)
                    ) { Text("Try again") }
            }
        }
        return
    }
    SharingSwitchRow(
        icon = Icons.Default.LocationOn,
        title = "Share my live location",
        subtitle = if (consent?.locationEnabled == true) {
            "On — a visible notification shows while you share, with Stop sharing."
        } else {
            "Off — your location is not collected or uploaded."
        },
        checked = consent?.locationEnabled == true,
        enabled = !state.loading,
        iconTint = tokens.amberText,
        iconContainer = tokens.amberSoft
    ) { enabled ->
        if (enabled && !SharingPermissions.hasForegroundLocation(context)) {
            locationPermission.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else {
            message = null
            vm.setSharingConsent(enabled, consent?.screenTimeEnabled == true)
        }
    }
    SharingSwitchRow(
        icon = Icons.Default.Schedule,
        title = "Share my screen time",
        subtitle = if (consent?.screenTimeEnabled == true) {
            if (SharingPermissions.hasUsageAccess(context)) {
                "On — today's app usage uploads a few times a day."
            } else {
                "On, but Android Usage Access is not granted yet, so nothing uploads."
            }
        } else {
            "Off — your app usage stays on this phone."
        },
        checked = consent?.screenTimeEnabled == true,
        enabled = !state.loading,
        iconTint = tokens.amberText,
        iconContainer = tokens.amberSoft
    ) { enabled ->
        message = null
        vm.setSharingConsent(consent?.locationEnabled == true, enabled)
        if (enabled && !SharingPermissions.hasUsageAccess(context)) {
            message = "Grant Usage Access for TANDEM in Android settings so screen time can be read."
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
    message?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    WhoCanSeeMe(state, "LOCATION")
}

/**
 * Admin sharing controls for User Management: a quick "Share my data"
 * section (admin as subject, per member and type) plus the full
 * viewer x subject x type matrix editor. Every toggle saves immediately.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdminSharingSection(state: AppState, vm: AppViewModel) {
    val matrix = state.sharingPermissions
    LaunchedEffect(state.role, matrix == null) {
        if (state.role == "MASTER_ADMIN" && matrix == null) vm.loadSharingPermissions()
    }
    TandemSectionHeader(
        title = "Sharing access",
        subtitle = "Who may view whose location, screen time and modules. " +
            "A member's own switch must also be on for location and screen time."
    )
    if (matrix == null) {
        TandemPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Sharing permissions are loading…", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                        onClick = { vm.loadSharingPermissions() },
                        modifier = Modifier.heightIn(min = LocalTandemSpacing.current.minTouchTarget)
                    ) { Text("Reload") }
            }
        }
        return
    }
    val users = matrix.safeUsers()
    val permissions = matrix.safePermissions()
    val admin = users.firstOrNull { it.masterAdmin }
    val members = users.filter { !it.masterAdmin }
    fun allowed(viewerId: Long, subjectId: Long, type: String): Boolean =
        permissions.firstOrNull {
            it.viewerId == viewerId && it.subjectId == subjectId && it.type == type
        }?.allowed == true

    if (admin != null && members.isNotEmpty()) {
        var shareWithId by remember(members.map { it.id }) {
            mutableStateOf(members.firstOrNull()?.id)
        }
        TandemSectionLabel("Share my data")
        Text(
            "Choose a member, then pick what of yours they may view. " +
                "Your own location and screen-time switches must be on too.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            members.forEach { member ->
                FilterChip(
                    selected = shareWithId == member.id,
                    onClick = { shareWithId = member.id },
                     label = { Text(member.safeName()) },
                    modifier = Modifier.heightIn(min = LocalTandemSpacing.current.minTouchTarget)
                )
            }
        }
        val shareWith = members.firstOrNull { it.id == shareWithId }
        if (shareWith != null) {
            sharingTypeKeys.forEach { type ->
                SharingSwitchRow(
                    icon = if (type == "LOCATION") Icons.Default.LocationOn else Icons.Default.Schedule,
                    title = sharingTypeLabel(type),
                    subtitle = "${shareWith.safeName()} can view my ${sharingTypeLabel(type).lowercase()}",
                    checked = allowed(shareWith.id, admin.id, type),
                    enabled = !state.loading
                ) { enabled ->
                    vm.setSharingPermission(shareWith.id, admin.id, type, enabled)
                }
            }
        }
    }

    TandemSectionLabel("Permission matrix")
    if (users.size < 2) {
        Text(
            "Add at least one member account to set sharing access.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    var viewerId by remember(users.map { it.id }) {
        mutableStateOf(members.firstOrNull()?.id ?: users.firstOrNull()?.id)
    }
    var subjectId by remember(users.map { it.id }) {
        mutableStateOf(admin?.id ?: users.firstOrNull { it.id != viewerId }?.id)
    }
    Text("Viewer · who receives access", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        users.forEach { user ->
            FilterChip(
                selected = viewerId == user.id,
                onClick = { viewerId = user.id },
                label = { Text(user.safeName() + if (user.masterAdmin) " (admin)" else "") },
                modifier = Modifier.heightIn(min = LocalTandemSpacing.current.minTouchTarget)
            )
        }
    }
    Text("Subject · whose data", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        users.forEach { user ->
            FilterChip(
                selected = subjectId == user.id,
                onClick = { subjectId = user.id },
                label = { Text(user.safeName() + if (user.masterAdmin) " (admin)" else "") },
                modifier = Modifier.heightIn(min = LocalTandemSpacing.current.minTouchTarget)
            )
        }
    }
    val viewer = users.firstOrNull { it.id == viewerId }
    val subject = users.firstOrNull { it.id == subjectId }
    when {
        viewer == null || subject == null -> Text(
            "Pick a viewer and a subject.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        viewer.id == subject.id -> Text(
            "Everyone always sees their own data; no self grant is needed.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        else -> {
            if (viewer.masterAdmin) {
                Text(
                    "As admin you can already view consenting members; these switches " +
                        "record the stored grant.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            sharingTypeKeys.forEach { type ->
                SharingSwitchRow(
                    icon = if (type == "LOCATION") Icons.Default.LocationOn else Icons.Default.Schedule,
                    title = sharingTypeLabel(type),
                    subtitle = "${viewer.safeName()} can view ${subject.safeName()}'s " +
                        sharingTypeLabel(type).lowercase(),
                    checked = allowed(viewer.id, subject.id, type),
                    enabled = !state.loading
                ) { enabled ->
                    vm.setSharingPermission(viewer.id, subject.id, type, enabled)
                }
            }
        }
    }
    Button(
        onClick = { vm.loadSharingPermissions() },
        enabled = !state.loading,
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = LocalTandemSpacing.current.minTouchTarget)
    ) { Text("Reload sharing access") }
}
