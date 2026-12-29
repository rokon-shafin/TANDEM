package com.tandem.mobile.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tandem.mobile.data.LiveLocationDto
import com.tandem.mobile.sharing.LocationSharingService
import com.tandem.mobile.sharing.SharingPermissions
import kotlinx.coroutines.delay

/**
 * Google-Maps-like live location screen: slim status hero, member chips, a
 * full-bleed OpenStreetMap, floating recenter/follow controls and a bottom
 * member card. Polls every 10 seconds while resumed (single-flight, silent)
 * and animates markers between fixes. Sharing is opt-in, visible and
 * pausable from here, the notification and Settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocationMapScreen(state: AppState, vm: AppViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(true) }
    var permissionTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    resumed = true
                    permissionTick++
                }
                Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(resumed) {
        if (resumed) {
            vm.refreshSharingMe()
            while (true) {
                vm.pollLiveLocations()
                delay(10_000L)
            }
        }
    }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val me = state.sharingMe
    val consent = me?.safeConsent()
    val sharingOn = consent?.locationEnabled == true
    val hasForeground = remember(permissionTick) {
        SharingPermissions.hasForegroundLocation(context)
    }
    val hasBackground = remember(permissionTick) {
        SharingPermissions.hasBackgroundLocation(context)
    }
    val hasPrecise = remember(permissionTick) {
        SharingPermissions.hasPreciseLocation(context)
    }

    var selectedUserId by rememberSaveable { mutableStateOf<Long?>(null) }
    var follow by rememberSaveable { mutableStateOf(true) }
    var trailHours by rememberSaveable { mutableIntStateOf(24) }
    var recenterSignal by remember { mutableIntStateOf(0) }
    var onboardingOpen by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val liveById = state.liveLocations.associateBy { it.userId }
    val selected: LiveLocationDto? = selectedUserId?.let { liveById[it] }
    LaunchedEffect(selectedUserId, trailHours) {
        selectedUserId?.let { vm.loadLocationHistory(it, trailHours) }
    }

    // Animate markers between polled fixes over ~900 ms.
    var displayed by remember { mutableStateOf<Map<Long, GeoPoint>>(emptyMap()) }
    LaunchedEffect(state.liveLocations) {
        val targets = state.liveLocations.associate {
            it.userId to GeoPoint(it.latitude, it.longitude)
        }
        val start = displayed
        if (start.isEmpty() || targets.keys.any { it !in start }) {
            displayed = targets
            return@LaunchedEffect
        }
        val startedAt = System.currentTimeMillis()
        while (true) {
            val fraction = ((System.currentTimeMillis() - startedAt) / 900f).coerceIn(0f, 1f)
            displayed = targets.mapValues { (userId, target) ->
                val from = start[userId] ?: target
                interpolateGeoPoint(from, target, fraction)
            }
            if (fraction >= 1f) break
            delay(16L)
        }
    }

    fun turnSharingOn() {
        message = null
        vm.setSharingConsent(
            locationEnabled = true,
            screenTimeEnabled = consent?.screenTimeEnabled == true
        )
        state.accountId?.let { LocationSharingService.start(context, it) }
    }
    fun pauseSharing() {
        LocationSharingService.stop(context)
        vm.setSharingConsent(
            locationEnabled = false,
            screenTimeEnabled = consent?.screenTimeEnabled == true
        )
    }

    val foregroundPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        permissionTick++
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            turnSharingOn()
            // Stay in the sheet so the optional background upgrade is offered.
        } else {
            message = "Location permission was not granted, so sharing stays off."
        }
    }
    val backgroundPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionTick++ }

    val chipPeople = remember(state.liveLocations, me) {
        val people = linkedMapOf<Long, String>()
        state.liveLocations.forEach { people[it.userId] = it.safeName() }
        me?.safeCanView()
            ?.filter { "LOCATION" in it.safeTypes() }
            ?.forEach { people.putIfAbsent(it.userId, it.safeName()) }
        people.entries.map { it.key to it.value }
    }
    val liveCount = state.liveLocations.count {
        !isLocationStale(parseRecordedAtMillis(it.recordedAt), nowMillis)
    }
    val viewers = me?.safeViewers()?.filter { "LOCATION" in it.safeTypes() }.orEmpty()

    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Slim status hero; right side stays clear of the floating app actions.
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(rememberTandemHeroBrush())
                .padding(start = 18.dp, end = 150.dp, top = 14.dp, bottom = 14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "LOCATION",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.82f)
                )
                Text(
                    "Live location",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    when {
                        sharingOn && hasForeground ->
                            "Sharing on · $liveCount live now"
                        sharingOn -> "Sharing on · permission needed"
                        else -> "Sharing off · $liveCount live now"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f)
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedUserId == null,
                onClick = { selectedUserId = null; follow = false },
                label = { Text("All") }
            )
            chipPeople.forEach { (userId, name) ->
                val point = liveById[userId]
                val stale = point == null ||
                    isLocationStale(parseRecordedAtMillis(point.recordedAt), nowMillis)
                FilterChip(
                    selected = selectedUserId == userId,
                    onClick = {
                        selectedUserId = userId
                        follow = true
                        recenterSignal++
                    },
                    leadingIcon = {
                        Box(
                            Modifier.size(9.dp).clip(CircleShape).background(
                                if (stale) MaterialTheme.colorScheme.outline
                                else MaterialTheme.colorScheme.tertiary
                            )
                        )
                    },
                    label = { Text(name + if (userId == state.accountId) " (you)" else "") }
                )
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(24.dp))) {
            val members = state.liveLocations.map { dto ->
                MapMember(
                    userId = dto.userId,
                    displayName = dto.safeName(),
                    point = displayed[dto.userId] ?: GeoPoint(dto.latitude, dto.longitude),
                    accuracyMeters = dto.accuracyMeters,
                    stale = isLocationStale(parseRecordedAtMillis(dto.recordedAt), nowMillis)
                )
            }
            val trail = if (selectedUserId != null &&
                state.locationHistorySubjectId == selectedUserId
            ) {
                simplifyTrail(state.locationHistory.map { GeoPoint(it.latitude, it.longitude) })
            } else {
                emptyList()
            }
            TandemMapView(
                members = members,
                selectedUserId = selectedUserId,
                trail = trail,
                followPoint = if (follow && selectedUserId != null) {
                    displayed[selectedUserId]
                } else {
                    null
                },
                recenterSignal = recenterSignal,
                onMarkerClick = { userId ->
                    selectedUserId = userId
                    follow = true
                },
                onUserDrag = { if (follow) follow = false },
                modifier = Modifier.fillMaxSize()
            )
            Column(
                Modifier.align(Alignment.TopEnd).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp
                ) {
                    IconButton(onClick = {
                        if (selectedUserId == null) {
                            state.accountId?.let { selectedUserId = it }
                        }
                        follow = true
                        recenterSignal++
                    }) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Recenter")
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = if (follow && selectedUserId != null) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    shadowElevation = 4.dp
                ) {
                    IconButton(onClick = {
                        follow = !follow
                        if (follow) recenterSignal++
                    }) {
                        Icon(
                            Icons.Default.Navigation,
                            contentDescription = if (follow) "Stop following" else "Follow"
                        )
                    }
                }
            }
            if (state.liveLocations.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                ) {
                    Text(
                        "No live locations yet. Members appear here while their " +
                            "sharing switch is on and they have shared a point.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        // Bottom member card.
        TandemPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selected == null) {
                    Text(
                        if (selectedUserId == null) "Everyone you can see"
                        else "No point shared yet",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${state.liveLocations.size} member(s) on the map · " +
                            "tap a name or marker for details, trail and directions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val recordedAt = parseRecordedAtMillis(selected.recordedAt)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TandemHeroAvatar(markerInitials(selected.safeName()))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                selected.safeName() +
                                    if (selected.userId == state.accountId) " (you)" else "",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                buildString {
                                    append(lastSeenLabel(recordedAt, nowMillis))
                                    selected.accuracyMeters?.let {
                                        append(" · ±${it.toInt()} m")
                                    }
                                    selected.batteryPercent?.let { append(" · battery $it%") }
                                    append(
                                        if (isLocationStale(recordedAt, nowMillis)) {
                                            " · not live"
                                        } else {
                                            " · live"
                                        }
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(onClick = {
                            openDirections(
                                context,
                                selected.latitude,
                                selected.longitude,
                                selected.safeName()
                            )
                        }) { Text("Directions") }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Trail",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        listOf(1, 6, 24).forEach { hours ->
                            FilterChip(
                                selected = trailHours == hours,
                                onClick = { trailHours = hours },
                                label = { Text("${hours}h") }
                            )
                        }
                        if (state.locationHistorySubjectId == selectedUserId &&
                            state.locationHistory.isEmpty()
                        ) {
                            Text(
                                "No trail in this window",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Consent row: visible switch, who can see me, pause.
        TandemPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            "Share my live location",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            when {
                                sharingOn && hasForeground && hasBackground ->
                                    "On, including in the background. Notification stays visible."
                                sharingOn && hasForeground ->
                                    "On while the app can run. Allow all the time for background updates."
                                sharingOn -> "On, but Android permission is missing."
                                else -> "Off. Your location is not collected."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = sharingOn,
                        enabled = !state.loading && me != null,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                if (hasForeground) {
                                    turnSharingOn()
                                    if (!hasBackground) onboardingOpen = true
                                } else {
                                    onboardingOpen = true
                                }
                            } else {
                                pauseSharing()
                            }
                        }
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (viewers.isEmpty()) {
                            "Visible to: nobody right now"
                        } else {
                            "Visible to: " + viewers.joinToString { it.safeName() }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (sharingOn) {
                        TextButton(onClick = { pauseSharing() }, enabled = !state.loading) {
                            Text("Pause sharing")
                        }
                    }
                    TextButton(onClick = { onboardingOpen = true }) {
                        Text("Permissions")
                    }
                }
                message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    if (onboardingOpen) {
        TandemPopup(
            onDismissRequest = { onboardingOpen = false },
            title = { Text("Location permission") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Sharing is opt-in and visible: while it is on, a notification " +
                            "shows with Stop sharing, and you can pause here or in Settings " +
                            "at any time. Revoking Android permission also stops it.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "1. Allow location" +
                            if (hasPrecise) " — precise location granted."
                            else if (hasForeground) " — approximate location granted; precise is better."
                            else " — precise or approximate, your choice.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!hasForeground || !hasPrecise) {
                        Button(
                            onClick = {
                                foregroundPermission.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Allow location") }
                    }
                    Text(
                        "2. Optional: Allow all the time" +
                            if (hasBackground) " — granted, updates continue in the background."
                            else " — lets updates continue when TANDEM is closed. " +
                                "In Android settings choose Permissions, Location, Allow all the time.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!hasBackground && hasForeground) {
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                                    backgroundPermission.launch(
                                        Manifest.permission.ACCESS_BACKGROUND_LOCATION
                                    )
                                } else {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.parse("package:" + context.packageName)
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Open location settings") }
                    }
                    Text(
                        "3. Battery: if updates stop when the phone sleeps, set TANDEM " +
                            "battery use to Unrestricted in Android settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Battery settings") }
                    message?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onboardingOpen = false }) { Text("Done") }
            },
            dismissButton = {
                TextButton(onClick = { onboardingOpen = false }) { Text("Close") }
            }
        )
    }
}

private fun openDirections(
    context: android.content.Context,
    latitude: Double,
    longitude: Double,
    label: String
) {
    val navigation = Intent(
        Intent.ACTION_VIEW,
        Uri.parse(directionsNavigationUri(latitude, longitude))
    ).setPackage("com.google.android.apps.maps")
    try {
        context.startActivity(navigation)
        return
    } catch (missing: ActivityNotFoundException) {
        // Fall through to a generic geo intent.
    }
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(directionsGeoUri(latitude, longitude, label)))
        )
        return
    } catch (missing: ActivityNotFoundException) {
        // Fall through to the web.
    }
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(directionsWebUri(latitude, longitude)))
        )
    }
}
