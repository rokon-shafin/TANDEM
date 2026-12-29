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

/**
 * "Who can see me" from GET sharing/me. With [type] null every category is
 * listed per viewer; otherwise only viewers of that category.
 */
@Composable
internal fun WhoCanSeeMe(state: AppState, type: String?) {
    val allViewers = state.sharingMe?.safeViewers().orEmpty()
    val grouped = whoCanSeeMe(allViewers)
        .map { (name, types) -> name to if (type == null) types else types.filter { it == type } }
        .filter { it.second.isNotEmpty() }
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
            if (state.sharingMe == null) {
                Text(
                    "Sharing choices could not be loaded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (grouped.isEmpty()) {
                val me = state.sharingMe
                Text(
                    whoCanSeeMeEmptyMessage(
                        masterAdmin = me?.masterAdmin == true,
                        onboardingCompleted = me?.isOnboardingCompleted() == true,
                        locationEnabled = me?.safeConsent()?.locationEnabled == true,
                        screenTimeEnabled = me?.safeConsent()?.screenTimeEnabled == true
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                grouped.forEach { (name, types) ->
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
                                markerInitials(name),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                types.joinToString { sharingTypeLabel(it) },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shown wherever a consent switch could complete onboarding: the first
 * save makes module data visible per the agreement, so say so before the
 * switch is touched, not after.
 */
@Composable
internal fun OnboardingVisibilityNote(state: AppState) {
    val me = state.sharingMe ?: return
    if (me.isOnboardingCompleted()) return
    TandemPanel(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .padding(LocalTandemSpacing.current.cardPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "Sharing setup is not completed yet",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                onboardingVisibilityText(me.masterAdmin),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Saving either switch below completes setup. If you are not " +
                    "ready, leave both switches as they are and finish " +
                    "Permissions & sharing setup when you agree.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
    var setupOpen by remember { mutableStateOf(false) }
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
    OnboardingVisibilityNote(state)
    SharingSwitchRow(
        icon = Icons.Default.LocationOn,
        title = "Share my live location",
        subtitle = if (consent?.locationEnabled == true) {
            "On — a visible notification shows while you share; tap it to pause here."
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
    state.sharingError?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { setupOpen = true },
            modifier = Modifier.heightIn(min = LocalTandemSpacing.current.minTouchTarget)
        ) { Text("Permissions & sharing setup") }
        if (consent?.locationEnabled == true || consent?.screenTimeEnabled == true) {
            OutlinedButton(
                onClick = { vm.setSharingConsent(false, false) },
                enabled = !state.loading,
                modifier = Modifier.heightIn(min = LocalTandemSpacing.current.minTouchTarget)
            ) { Text("Pause all sharing") }
        }
    }
    WhoCanSeeMe(state, null)
    if (setupOpen) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { setupOpen = false },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false
            )
        ) {
            androidx.compose.material3.Surface(
                Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background
            ) {
                SharingOnboardingScreen(state, vm) { setupOpen = false }
            }
        }
    }
}

/**
 * Admin sharing controls for User Management.
 *
 * Direction is always viewer -> subject: pick who receives access (the
 * viewer), then each subject row lists the categories that viewer may
 * read. "Share my data" is the same matrix with the admin as subject.
 * Every toggle saves immediately and reports the saved direction.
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
        subtitle = "Pick a viewer, then choose whose data they may view, category " +
            "by category. A member's own switch must also be on for location " +
            "and screen time."
    )
    if (matrix == null) {
        TandemPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    state.sharingError ?: "Sharing permissions are loading…",
                    style = MaterialTheme.typography.bodyMedium
                )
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
        sharingGrantAllowed(permissions, viewerId, subjectId, type)
    fun effective(viewerId: Long, subjectId: Long, type: String): Boolean =
        sharingEffectiveAllowed(permissions, viewerId, subjectId, type)

    state.adminNotice?.let { notice ->
        Text(
            notice,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }

    if (admin != null && members.isNotEmpty()) {
        var shareWithId by remember(members.map { it.id }) {
            mutableStateOf(members.firstOrNull()?.id)
        }
        TandemSectionLabel("Share my data")
        Text(
            "You are the subject here. Choose a member (the viewer), then pick " +
                "what of yours they may view. Your own location and screen-time " +
                "switches must be on too.",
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
            SubjectCategoryToggles(
                subject = admin,
                viewer = shareWith,
                subjectName = "You (${admin.safeName()})",
                checked = { type -> allowed(shareWith.id, admin.id, type) },
                effective = { type -> effective(shareWith.id, admin.id, type) },
                enabled = !state.loading
            ) { type, enabled ->
                vm.setSharingPermission(shareWith.id, admin.id, type, enabled)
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
    Text(
        "1 · Viewer — who receives access",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold
    )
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
    val viewer = users.firstOrNull { it.id == viewerId }
    if (viewer == null) {
        Text(
            "Pick a viewer.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Text(
        "2 · Subjects — whose data ${viewer.safeName()} may view",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold
    )
    if (viewer.masterAdmin) {
        Text(
            "As Master Admin you can already view every member who completed " +
                "sharing setup; location and screen time still need that " +
                "member's own switch on. These toggles record the stored grant.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    users.filter { it.id != viewer.id }.forEach { subject ->
        SubjectCategoryToggles(
            subject = subject,
            viewer = viewer,
            subjectName = subject.safeName() + if (subject.masterAdmin) " (admin)" else "",
            checked = { type -> allowed(viewer.id, subject.id, type) },
            effective = { type -> effective(viewer.id, subject.id, type) },
            enabled = !state.loading
        ) { type, enabled ->
            vm.setSharingPermission(viewer.id, subject.id, type, enabled)
        }
    }
    Text(
        "Everyone always sees their own data; no self grant is needed. " +
            "Changes save immediately and the member sees them under " +
            "Settings, Who can see me.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Button(
        onClick = { vm.loadSharingPermissions() },
        enabled = !state.loading,
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = LocalTandemSpacing.current.minTouchTarget)
    ) { Text("Reload sharing access") }
}

/**
 * One subject row: name + setup/consent status, then a toggle per category
 * with its effective-visibility note. The switch is the stored grant;
 * [effective] (server effectiveAllowed) says whether the viewer can
 * actually see it right now, and the note explains any gap.
 */
@Composable
private fun SubjectCategoryToggles(
    subject: com.tandem.mobile.data.SharingUserDto,
    viewer: com.tandem.mobile.data.SharingUserDto,
    subjectName: String,
    checked: (String) -> Boolean,
    effective: (String) -> Boolean,
    enabled: Boolean,
    onToggle: (String, Boolean) -> Unit
) {
    val spacing = LocalTandemSpacing.current
    TandemPanel(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                subjectName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                buildString {
                    if (subject.masterAdmin) {
                        append("Admin subject: visible only where granted. ")
                    } else if (subject.onboardingCompleted) {
                        append("Sharing setup completed. ")
                    } else {
                        append(
                            "Sharing setup NOT completed — nothing is " +
                                "visible until they finish it on their phone. "
                        )
                    }
                    append(
                        "Location switch " +
                            if (subject.locationEnabled) "on" else "off"
                    )
                    append(
                        " · screen-time switch " +
                            if (subject.screenTimeEnabled) "on." else "off."
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "${viewer.safeName()} can view:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            sharingTypeKeys.forEach { type ->
                val isChecked = checked(type)
                val isEffective = effective(type)
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = spacing.minTouchTarget),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            sharingTypeLabel(type),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        matrixCellNote(
                            viewer, subject, type, isChecked, isEffective
                        )?.let { note ->
                            Text(
                                note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = isChecked,
                        onCheckedChange = { onToggle(type, it) },
                        enabled = enabled
                    )
                }
            }
        }
    }
}
