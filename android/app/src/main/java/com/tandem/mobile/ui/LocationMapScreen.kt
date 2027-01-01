package com.tandem.mobile.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Fullscreen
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.tandem.mobile.data.LiveLocationDto
import com.tandem.mobile.sharing.LocationSharingService
import com.tandem.mobile.sharing.SharingPermissions
import kotlinx.coroutines.delay

/**
 * Preview-redesigned live location screen: appbar composition on the theme
 * hero band, 320dp live map with live pill and follow/recenter controls,
 * 58dp member chips, one sharing card with the quiet-notification note,
 * then the selected member's details, trail and directions. Polls every 10 seconds while resumed (single-flight, silent)
 * and animates markers between fixes. Sharing is opt-in, visible and
 * pausable from here and Settings (the notification only opens this screen).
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
            vm.refreshSharingMembers()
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

    // Display-only own fix. The map must be able to locate *me* even while
    // the first upload is in flight or the backend row has not come back;
    // this never uploads and is only read with Android permission granted.
    var localSelfPoint by remember(state.accountId) { mutableStateOf<GeoPoint?>(null) }
    var localSelfAccuracy by remember(state.accountId) { mutableStateOf<Double?>(null) }
    var localSelfAtMillis by remember(state.accountId) { mutableStateOf<Long?>(null) }
    LaunchedEffect(resumed, hasForeground, permissionTick, state.accountId) {
        if (!hasForeground) {
            localSelfPoint = null
            localSelfAccuracy = null
            localSelfAtMillis = null
            return@LaunchedEffect
        }
        if (!resumed) return@LaunchedEffect
        val effectJob = coroutineContext[kotlinx.coroutines.Job]
        fun acceptFix(location: android.location.Location) {
            if (effectJob?.isActive == false) return
            val point = GeoPoint(location.latitude, location.longitude)
            val time = location.time.takeIf { it > 0L } ?: return
            if (!point.isValidMapPoint() || time < (localSelfAtMillis ?: 0L)) return
            localSelfPoint = point
            localSelfAccuracy = if (location.hasAccuracy()) location.accuracy.toDouble() else null
            localSelfAtMillis = time
        }
        while (true) {
            runCatching {
                LocationServices.getFusedLocationProviderClient(context)
                    .getCurrentLocation(
                        Priority.PRIORITY_HIGH_ACCURACY,
                        CancellationTokenSource().token
                    )
                    .addOnSuccessListener { location ->
                        if (location != null) acceptFix(location)
                    }
            }
            run {
                val manager = context.getSystemService(LocationManager::class.java)
                val lastKnown = listOf(
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER
                ).mapNotNull { provider ->
                    runCatching { manager?.getLastKnownLocation(provider) }.getOrNull()
                }.maxByOrNull { it.time }
                if (lastKnown != null) acceptFix(lastKnown)
            }
            delay(15_000L)
        }
    }

    // Keyed by account: a selection from the previous account on this
    // phone must never carry into the next account's map.
    var selectedUserId by rememberSaveable(state.accountId) { mutableStateOf<Long?>(state.accountId) }
    var follow by rememberSaveable { mutableStateOf(true) }
    var trailHours by rememberSaveable { mutableIntStateOf(24) }
    var recenterSignal by remember { mutableIntStateOf(0) }
    var onboardingOpen by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var trailVisible by rememberSaveable { mutableStateOf(true) }
    var zoomSignal by remember { mutableIntStateOf(0) }
    var fullScreenMap by rememberSaveable(state.accountId) { mutableStateOf(false) }
    var styleReloadSignal by remember { mutableIntStateOf(0) }
    var mapStyleError by remember { mutableStateOf<String?>(null) }
    var mapStyleLoaded by remember { mutableStateOf(false) }
    val systemDark = isSystemInDarkTheme()
    val darkMap = when (state.deviceAppearance.theme.uppercase()) {
        "DARK", "GRADIENT" -> true
        "SYSTEM" -> systemDark
        else -> false
    }

    // If a background start was refused earlier, retry while the user is
    // looking at this screen and consent + permission both hold. start()
    // re-checks eligibility and never throws.
    LaunchedEffect(resumed, sharingOn, hasForeground) {
        if (resumed && sharingOn && hasForeground) {
            val accountId = state.accountId
            if (accountId != null && !LocationSharingService.start(context, accountId)) {
                message = "Sharing is on, but Android would not start it yet. " +
                    "Check location permission, then reopen this screen."
            }
        }
    }

    // Selector from the unified member list: blocked members stay visible
    // with their reason instead of silently missing from the map screen.
    val chipPeople = remember(state.sharingMembers, state.role, me?.masterAdmin) {
        buildPeople(
            state.sharingMembers,
            viewerIsMasterAdmin = state.role == "MASTER_ADMIN" ||
                me?.masterAdmin == true
        )
    }
    val selectedPerson = chipPeople.firstOrNull { it.userId == selectedUserId }
    val liveById = state.liveLocations.associateBy { it.userId }
    val selected: LiveLocationDto? = selectedUserId?.let { liveById[it] }
    LaunchedEffect(selectedUserId, trailHours, selectedPerson?.viewableTypes) {
        val person = selectedPerson
        if (person != null && person.canRead("LOCATION")) {
            vm.loadLocationHistory(person.userId, trailHours)
        }
    }

    // Animate markers between polled fixes over ~600 ms at ~10fps. Each
    // frame writes state read by the whole screen and re-syncs GeoJSON;
    // 33ms frames starved MapLibre source parsing. Identical fixes skip.
    var displayed by remember { mutableStateOf<Map<Long, GeoPoint>>(emptyMap()) }
    LaunchedEffect(state.liveLocations) {
        val targets = state.liveLocations.associate {
            it.userId to GeoPoint(it.latitude, it.longitude)
        }
        val start = displayed
        if (start.isEmpty() || targets.keys.any { it !in start } || targets == start) {
            displayed = targets
            return@LaunchedEffect
        }
        val startedAt = System.currentTimeMillis()
        while (true) {
            val fraction = ((System.currentTimeMillis() - startedAt) / 600f).coerceIn(0f, 1f)
            displayed = targets.mapValues { (userId, target) ->
                val from = start[userId] ?: target
                interpolateGeoPoint(from, target, fraction)
            }
            if (fraction >= 1f) break
            delay(100L)
        }
    }

    fun turnSharingOn() {
        message = null
        // Do NOT start the service here: consent saves asynchronously and
        // SharingConsentSync mirrors it into SharingStore, then starts the
        // service. Starting immediately raced that save — the service saw
        // consent still off, stopped before startForeground(), and Android
        // crashed the app (ForegroundServiceDidNotStartInTimeException).
        // If the save fails, the switch stays off and the error toast shows.
        vm.setSharingConsent(
            locationEnabled = true,
            screenTimeEnabled = consent?.screenTimeEnabled == true
        )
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

    val liveCount = state.liveLocations.count {
        !isLocationStale(parseRecordedAtMillis(it.recordedAt), nowMillis)
    }
    val viewers = me?.safeViewers()?.filter { "LOCATION" in it.safeTypes() }.orEmpty()

    val spacing = LocalTandemSpacing.current
    val tokens = rememberTandemSurfaceTokens()
    val freshestMillis = state.liveLocations
        .mapNotNull { parseRecordedAtMillis(it.recordedAt) }
        .maxOrNull()
    Column(
        Modifier.fillMaxSize().statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(
                start = spacing.pagePadding,
                end = spacing.pagePadding,
                top = 10.dp,
                bottom = spacing.pagePadding
            ),
        verticalArrangement = Arrangement.spacedBy(spacing.pageGap)
    ) {
        // Preview plain appbar on the page ground; end reserve keeps the
        // title clear of the overlaid action tiles.
        Box(
            Modifier.fillMaxWidth()
                .padding(end = 150.dp, top = 2.dp, bottom = 2.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "LIVE SHARING",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Location",
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "$liveCount live",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.softText ?: MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.clip(RoundedCornerShape(TandemRadii.pill))
                            .background(tokens.primarySoft)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                    Text(
                        when {
                            sharingOn && hasForeground -> "Sharing on"
                            sharingOn -> "Sharing on · permission needed"
                            else -> "Sharing off"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Live map first. On short screens the expand control opens the same
        // map in a full-screen dialog so the map does not compete with the
        // member and sharing panels for vertical space.
        if (!fullScreenMap) {
        Box(
            Modifier.fillMaxWidth().height(520.dp)
                .clip(RoundedCornerShape(TandemRadii.hero))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(TandemRadii.hero))
        ) {
            val serverMembers = state.liveLocations.map { dto ->
                MapMember(
                    userId = dto.userId,
                    displayName = dto.safeName(),
                    point = displayed[dto.userId] ?: GeoPoint(dto.latitude, dto.longitude),
                    accuracyMeters = dto.accuracyMeters,
                    stale = isLocationStale(parseRecordedAtMillis(dto.recordedAt), nowMillis)
                )
            }
            val members = withLocalSelfMarker(
                members = serverMembers,
                accountId = state.accountId,
                displayName = me?.displayName ?: "You",
                localPoint = localSelfPoint,
                localAccuracyMeters = localSelfAccuracy,
                serverSelfRecordedAtMillis = state.liveLocations
                    .firstOrNull { it.userId == state.accountId }
                    ?.let { parseRecordedAtMillis(it.recordedAt) },
                localRecordedAtMillis = localSelfAtMillis,
                nowMillis = nowMillis
            )
            val trail = if (trailVisible && selectedUserId != null &&
                state.locationHistorySubjectId == selectedUserId
            ) {
                simplifyTrail(state.locationHistory.map { GeoPoint(it.latitude, it.longitude) })
            } else {
                emptyList()
            }
            TandemMapView(
                members = members,
                selfUserId = state.accountId,
                selectedUserId = selectedUserId,
                trail = trail,
                // Follow the polled fix, not the animated marker: feeding
                // the animated point restarted the camera animation on
                // every marker frame.
                followPoint = if (follow && selectedUserId != null) {
                    if (selectedUserId == state.accountId) {
                        members.firstOrNull { it.userId == selectedUserId }?.point
                    } else {
                        selected?.let { GeoPoint(it.latitude, it.longitude) }
                    }
                } else {
                    null
                },
                recenterSignal = recenterSignal,
                onMarkerClick = { userId ->
                    selectedUserId = userId
                    follow = true
                },
                onUserDrag = { if (follow) follow = false },
                modifier = Modifier.fillMaxSize(),
                darkStyle = darkMap,
                zoomSignal = zoomSignal,
                styleReloadSignal = styleReloadSignal,
                onStyleLoaded = {
                    mapStyleLoaded = true
                    mapStyleError = null
                },
                onStyleError = { mapStyleError = it }
            )
            Surface(
                shape = RoundedCornerShape(TandemRadii.pill),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        Modifier.size(9.dp).clip(CircleShape).background(
                            if (liveCount > 0) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.outline
                        )
                    )
                    Text(
                        buildString {
                            append(
                                if (liveCount == 0 && localSelfPoint != null) {
                                    when {
                                        isLocationStale(localSelfAtMillis, nowMillis) ->
                                            "Device last seen " + lastSeenLabel(localSelfAtMillis, nowMillis).lowercase()
                                        !sharingOn -> "Device location · sharing off"
                                        else -> "Device location · awaiting live update"
                                    }
                                } else if (freshestMillis == null) {
                                    "No live points yet"
                                } else if (liveCount == 0) {
                                    "Last seen " + lastSeenLabel(freshestMillis, nowMillis).lowercase()
                                } else {
                                    "Live · updated " +
                                        lastSeenLabel(freshestMillis, nowMillis).lowercase()
                                }
                            )
                            append(" · ")
                            append(
                                when {
                                    sharingOn && hasForeground -> "Sharing on"
                                    sharingOn -> "Sharing on · permission needed"
                                    else -> "Sharing paused"
                                }
                            )
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Column(
                Modifier.align(Alignment.TopEnd).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(TandemRadii.iconButton),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant
                    ),
                    shadowElevation = 4.dp
                ) {
                    IconButton(
                        onClick = { fullScreenMap = true },
                        modifier = Modifier.size(spacing.minTouchTarget)
                    ) {
                        Icon(Icons.Default.Fullscreen, contentDescription = "Expand map")
                    }
                }
                listOf(
                    Icons.Default.Add to "Zoom in",
                    Icons.Default.Remove to "Zoom out"
                ).forEach { (icon, description) ->
                    Surface(
                        shape = RoundedCornerShape(TandemRadii.iconButton),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant
                        ),
                        shadowElevation = 4.dp
                    ) {
                        IconButton(
                            onClick = {
                                zoomSignal += if (description == "Zoom in") 1 else -1
                            },
                            modifier = Modifier.size(spacing.minTouchTarget)
                        ) {
                            Icon(icon, contentDescription = description)
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(TandemRadii.iconButton),
                    color = if (follow && selectedUserId != null) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (follow && selectedUserId != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    shadowElevation = 4.dp
                ) {
                    IconButton(
                        onClick = {
                            follow = !follow
                            if (follow) {
                                if (selectedUserId == null) selectedUserId = state.accountId
                                recenterSignal++
                            }
                        },
                        modifier = Modifier.size(spacing.minTouchTarget)
                    ) {
                        Icon(
                            Icons.Default.Navigation,
                            contentDescription = if (follow) "Stop following" else "Follow selected member"
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(TandemRadii.iconButton),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant
                    ),
                    shadowElevation = 4.dp
                ) {
                    IconButton(
                        onClick = {
                            if (selectedUserId == null) {
                                state.accountId?.let { selectedUserId = it }
                            }
                            follow = true
                            recenterSignal++
                        },
                        modifier = Modifier.size(spacing.minTouchTarget)
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Recenter map")
                    }
                }
            }
            if (mapStyleError != null) {
                Surface(
                    shape = RoundedCornerShape(TandemRadii.card),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    shadowElevation = 6.dp,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                ) {
                    Column(
                        Modifier.padding(spacing.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Map could not load",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "The free map style or tiles did not load " +
                                "(${mapStyleError}). Check the connection and retry; " +
                                "sharing itself is unaffected.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = {
                            mapStyleError = null
                            mapStyleLoaded = false
                            styleReloadSignal++
                        }) { Text("Retry map") }
                    }
                }
            } else if (!mapStyleLoaded) {
                Surface(
                    shape = RoundedCornerShape(TandemRadii.pill),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        "Loading map…",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
            selected?.let { member ->
                val recordedAt = parseRecordedAtMillis(member.recordedAt)
                Surface(
                    shape = RoundedCornerShape(TandemRadii.card),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                    shadowElevation = 6.dp,
                    modifier = Modifier.align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 34.dp)
                ) {
                    Column(
                        Modifier.padding(spacing.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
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
                                    markerInitials(member.safeName()),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    member.safeName() +
                                        if (member.userId == state.accountId) " (you)" else "",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    buildString {
                                        append(lastSeenLabel(recordedAt, nowMillis))
                                        member.accuracyMeters?.let {
                                            append(" · ±${it.toInt()} m accuracy")
                                        }
                                        member.batteryPercent?.let {
                                            append(" · battery $it%")
                                        }
                                        append(
                                            if (isLocationStale(recordedAt, nowMillis)) {
                                                " · not live"
                                            } else {
                                                " · live"
                                            }
                                        )
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    openDirections(
                                        context,
                                        member.latitude,
                                        member.longitude,
                                        member.safeName()
                                    )
                                },
                                modifier = Modifier.weight(1f)
                                    .heightIn(min = spacing.minTouchTarget)
                            ) { Text("Directions") }
                            OutlinedButton(
                                onClick = { trailVisible = !trailVisible },
                                modifier = Modifier.weight(1f)
                                    .heightIn(min = spacing.minTouchTarget)
                            ) {
                                Text(if (trailVisible) "Trail: on" else "Trail: off")
                            }
                        }
                    }
                }
            }
            if (state.liveLocations.isEmpty() && localSelfPoint == null && mapStyleError == null) {
                Surface(
                    shape = RoundedCornerShape(TandemRadii.card),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                ) {
                    Text(
                        state.sharingError ?: ("No live locations yet. Members appear " +
                            "here while their sharing switch is on and they have " +
                            "shared a point. If someone should be here, check People " +
                            "for whether they are shared with you."),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(spacing.cardPadding)
                    )
                }
            }
        }
        }

        // Member chips: 58dp cards, name over freshness, selected ringed.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MemberChipCard(
                name = "Everyone",
                detail = "${state.liveLocations.size} on the map",
                selected = selectedUserId == null
            ) {
                selectedUserId = null
                follow = false
            }
            chipPeople.forEach { person ->
                val userId = person.userId
                val point = liveById[userId]
                val recordedAt = point?.let { parseRecordedAtMillis(it.recordedAt) }
                val stale = point == null || isLocationStale(recordedAt, nowMillis)
                MemberChipCard(
                    name = if (person.isSelf) "You" else person.displayName,
                    detail = when {
                        person.accessFor("LOCATION") ==
                            CategoryAccess.NOT_ONBOARDED -> "Setup not finished"
                        person.accessFor("LOCATION") ==
                            CategoryAccess.CONSENT_OFF -> "Paused by member"
                        person.accessFor("LOCATION") ==
                            CategoryAccess.LOCKED -> "Not shared with you"
                        point == null -> "No point yet"
                        stale -> "Not live · ${lastSeenLabel(recordedAt, nowMillis).lowercase()}"
                        userId == state.accountId && point.batteryPercent != null ->
                            "Live · ${point.batteryPercent}% battery"
                        else -> "Live · ${lastSeenLabel(recordedAt, nowMillis).lowercase()}"
                    },
                    selected = selectedUserId == userId
                ) {
                    selectedUserId = userId
                    follow = true
                    recenterSignal++
                }
            }
        }

        OnboardingVisibilityNote(state)
        // Sharing card: one switch, who can see me, the quiet-notification
        // note, and pause/permissions kept visible.
        TandemPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TandemIconTile(
                        Icons.Default.LocationOn,
                        tint = tokens.amberText,
                        containerColor = tokens.amberSoft,
                        size = spacing.iconTile
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            when {
                                sharingOn && hasForeground -> "You're sharing live"
                                sharingOn -> "Sharing on · permission needed"
                                else -> "Sharing is paused"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            when {
                                !sharingOn -> "Off. Your location is not collected."
                                viewers.isEmpty() -> "Visible to nobody right now"
                                else -> "Visible to " +
                                    viewers.joinToString { it.safeName() } +
                                    " · updates while you move"
                            },
                            style = MaterialTheme.typography.bodyMedium,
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Default.NotificationsNone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp).padding(top = 1.dp)
                    )
                    Text(
                        "Quiet by design. The sharing notification stays one silent " +
                            "line at the bottom of your shade — important alerts always " +
                            "sit above it. Tap it to open this screen and pause.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (sharingOn && hasForeground && !hasBackground) {
                    Text(
                        "On while the app can run. Allow all the time for background updates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (sharingOn) {
                        TextButton(
                            onClick = { pauseSharing() },
                            enabled = !state.loading,
                            modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                        ) {
                            Text(
                                "Pause sharing",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    TextButton(
                        onClick = { onboardingOpen = true },
                        modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                    ) {
                        Text("Permissions", fontWeight = FontWeight.Bold)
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

        // Selected member detail: freshness, accuracy, battery, directions
        // and the trail window — kept below the sharing card.
        TandemPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selected == null) {
                    Text(
                        if (selectedUserId == null) "Everyone you can see"
                        else "No point shared yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (selectedUserId != null && selectedPerson != null &&
                            !selectedPerson.canRead("LOCATION")
                        ) {
                            peopleBlockedMessage(selectedPerson, "LOCATION")
                        } else {
                            "${state.liveLocations.size} member(s) on the map · " +
                                "tap a name or marker for details, trail and directions."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val recordedAt = parseRecordedAtMillis(selected.recordedAt)
                    Row(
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
                                markerInitials(selected.safeName()),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                selected.safeName() +
                                    if (selected.userId == state.accountId) " (you)" else "",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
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
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = {
                                openDirections(
                                    context,
                                    selected.latitude,
                                    selected.longitude,
                                    selected.safeName()
                                )
                            },
                            modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                        ) { Text("Directions") }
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
                                label = { Text("${hours}h") },
                                modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                            )
                        }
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

    if (fullScreenMap) {
        val serverMembers = state.liveLocations.map { dto ->
            MapMember(
                userId = dto.userId,
                displayName = dto.safeName(),
                point = displayed[dto.userId] ?: GeoPoint(dto.latitude, dto.longitude),
                accuracyMeters = dto.accuracyMeters,
                stale = isLocationStale(parseRecordedAtMillis(dto.recordedAt), nowMillis)
            )
        }
        val members = withLocalSelfMarker(
            members = serverMembers,
            accountId = state.accountId,
            displayName = me?.displayName ?: "You",
            localPoint = localSelfPoint,
            localAccuracyMeters = localSelfAccuracy,
            serverSelfRecordedAtMillis = state.liveLocations
                .firstOrNull { it.userId == state.accountId }
                ?.let { parseRecordedAtMillis(it.recordedAt) },
            localRecordedAtMillis = localSelfAtMillis,
            nowMillis = nowMillis
        )
        val trail = if (trailVisible && selectedUserId != null &&
            state.locationHistorySubjectId == selectedUserId
        ) {
            simplifyTrail(state.locationHistory.map { GeoPoint(it.latitude, it.longitude) })
        } else {
            emptyList()
        }
        Dialog(
            onDismissRequest = { fullScreenMap = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                TandemMapView(
                    members = members,
                    selfUserId = state.accountId,
                    selectedUserId = selectedUserId,
                    trail = trail,
                    followPoint = if (follow && selectedUserId != null) {
                        if (selectedUserId == state.accountId) {
                            members.firstOrNull { it.userId == selectedUserId }?.point
                        } else {
                            selected?.let { GeoPoint(it.latitude, it.longitude) }
                        }
                    } else null,
                    recenterSignal = recenterSignal,
                    onMarkerClick = { userId ->
                        selectedUserId = userId
                        follow = true
                    },
                    onUserDrag = { if (follow) follow = false },
                    modifier = Modifier.fillMaxSize(),
                    darkStyle = darkMap,
                    zoomSignal = zoomSignal,
                    styleReloadSignal = styleReloadSignal,
                    onStyleLoaded = {
                        mapStyleLoaded = true
                        mapStyleError = null
                    },
                    onStyleError = { mapStyleError = it }
                )
                Surface(
                    shape = RoundedCornerShape(TandemRadii.pill),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 5.dp,
                    modifier = Modifier.align(Alignment.TopStart)
                        .statusBarsPadding().padding(12.dp)
                ) {
                    TextButton(onClick = { fullScreenMap = false }) {
                        Text("Done")
                    }
                }
                Column(
                    Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Icons.Default.Add to "Zoom in",
                        Icons.Default.Remove to "Zoom out",
                        Icons.Default.MyLocation to "Recenter map"
                    ).forEach { (icon, description) ->
                        Surface(
                            shape = RoundedCornerShape(TandemRadii.iconButton),
                            color = MaterialTheme.colorScheme.surface,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant
                            ),
                            shadowElevation = 4.dp
                        ) {
                            IconButton(
                                onClick = {
                                    when (description) {
                                        "Zoom in" -> zoomSignal++
                                        "Zoom out" -> zoomSignal--
                                        else -> {
                                            if (selectedUserId == null) {
                                                state.accountId?.let { selectedUserId = it }
                                            }
                                            follow = true
                                            recenterSignal++
                                        }
                                    }
                                },
                                modifier = Modifier.size(spacing.minTouchTarget)
                            ) {
                                Icon(icon, contentDescription = description)
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(TandemRadii.pill),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 5.dp,
                    modifier = Modifier.align(Alignment.BottomStart)
                        .navigationBarsPadding().padding(12.dp)
                ) {
                    Text(
                        selected?.let {
                            "${it.safeName()} · ${lastSeenLabel(parseRecordedAtMillis(it.recordedAt), nowMillis)}"
                        } ?: "Live location · ${state.liveLocations.size} member(s)",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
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
                            "shows; tap it to open sharing controls, and pause here or in Settings " +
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

/** Preview member chip: name over freshness in a 58dp card, ringed when selected. */
@Composable
private fun MemberChipCard(
    name: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(TandemRadii.iconButton),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.widthIn(min = 112.dp).heightIn(min = 58.dp)
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
