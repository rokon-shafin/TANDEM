package com.tandem.mobile.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.tandem.mobile.sharing.ScreenTimeCollector
import com.tandem.mobile.sharing.ScreenTimeUploadWorker
import com.tandem.mobile.sharing.SharingPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Preview-redesigned screen-time screen: subject chips (you plus members
 * who granted you SCREEN_TIME), 1/7/30-day ranges, today's total as the
 * headline with the week as bars, and per-app meters with right-aligned times. Your own section carries the consent switch, the Usage Access grant
 * flow and Upload now. Nothing is read from anyone else's phone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScreenTimeScreen(state: AppState, vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(resumeTick) {
        if (resumeTick > 0) {
            vm.refreshSharingMe()
            vm.refreshSharingMembers()
        }
    }
    val hasUsageAccess = remember(resumeTick) { SharingPermissions.hasUsageAccess(context) }

    val me = state.sharingMe
    val consent = me?.safeConsent()
    val sharingOn = consent?.screenTimeEnabled == true
    val selfId = state.accountId
    val subjectId = state.screenTimeSubjectId ?: selfId
    // Selector from the unified member list; blocked members stay
    // selectable so selecting them explains why (not onboarded / no
    // grant / consent off) instead of hiding them.
    val subjects = remember(state.sharingMembers, state.role, me?.masterAdmin) {
        buildPeople(
            state.sharingMembers,
            viewerIsMasterAdmin = state.role == "MASTER_ADMIN" ||
                me?.masterAdmin == true
        )
    }
    val days = state.screenTimeDays.sortedBy { it.date.orEmpty() }
    val today = LocalDate.now().toString()
    val todayRow = days.lastOrNull { it.date == today } ?: days.lastOrNull()
    val maxDayMinutes = days.maxOfOrNull { it.totalMinutes }?.coerceAtLeast(1) ?: 1
    val topApps = remember(days) {
        val totals = linkedMapOf<String, Pair<String, Int>>()
        days.forEach { day ->
            day.safeApps().forEach { app ->
                val key = app.packageName ?: app.safeName()
                val current = totals[key]
                totals[key] = app.safeName() to ((current?.second ?: 0) + app.minutes)
            }
        }
        totals.values.sortedByDescending { it.second }.take(10)
    }
    val maxAppMinutes = topApps.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val dayFormatter = remember { DateTimeFormatter.ofPattern("EEE") }

    val spacing = LocalTandemSpacing.current
    val tokens = rememberTandemSurfaceTokens()
    val rangeTotalMinutes = days.sumOf { it.totalMinutes }.coerceAtLeast(1)
    val yesterdayRow = days.lastOrNull {
        it.date == LocalDate.now().minusDays(1).toString()
    }
    val weekDays = days.takeLast(7)
    val weekMaxMinutes = weekDays.maxOfOrNull { it.totalMinutes }?.coerceAtLeast(1) ?: 1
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
        // Preview plain appbar on the page ground (end reserve as Location).
        Box(
            Modifier.fillMaxWidth()
                .padding(end = 150.dp, top = 2.dp, bottom = 2.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    when {
                        sharingOn && hasUsageAccess -> "SYNCED AUTOMATICALLY"
                        sharingOn -> "SHARING ON · ACCESS NEEDED"
                        else -> "SHARING OFF"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Screen Time",
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    if (sharingOn) "Sharing on · pause any time"
                    else "Your usage stays on this phone",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        state.sharingError?.let { error ->
            Text(
                error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
        // Subject chips: you plus members who granted you SCREEN_TIME.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            subjects.forEach { person ->
                FilterChip(
                    selected = subjectId == person.userId,
                    onClick = {
                        vm.loadScreenTime(person.userId, state.screenTimeRangeDays)
                    },
                    label = {
                        Text(
                            person.displayName + when {
                                person.isSelf -> " (you)"
                                person.accessFor("SCREEN_TIME") ==
                                    CategoryAccess.NOT_ONBOARDED ->
                                    " (setup not finished)"
                                person.accessFor("SCREEN_TIME") ==
                                    CategoryAccess.CONSENT_OFF -> " (paused)"
                                person.accessFor("SCREEN_TIME") ==
                                    CategoryAccess.LOCKED -> " (locked)"
                                else -> ""
                            }
                        )
                    },
                    modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(1, 7, 30).forEach { range ->
                FilterChip(
                    selected = state.screenTimeRangeDays == range,
                    onClick = {
                        subjectId?.let { vm.loadScreenTime(it, range) }
                    },
                    label = { Text(if (range == 1) "Today" else "$range days") },
                    modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                )
            }
            OutlinedButton(
                onClick = {
                    subjectId?.let { vm.loadScreenTime(it, state.screenTimeRangeDays) }
                },
                modifier = Modifier.heightIn(min = spacing.minTouchTarget)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Text(" Refresh")
            }
        }

        // Today total as the headline, week as bars inside the same card.
        TandemPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    if (subjectId == selfId) "TODAY SO FAR" else "TODAY · SHARED WITH YOU",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    screenTimeLabel(todayRow?.totalMinutes ?: 0),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 46.sp,
                        lineHeight = 50.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.92).sp
                    )
                )
                Text(
                    buildString {
                        val todayMinutes = todayRow?.totalMinutes
                        val yesterdayMinutes = yesterdayRow?.totalMinutes
                        if (todayMinutes != null && yesterdayMinutes != null &&
                            todayRow?.date == today
                        ) {
                            val delta = todayMinutes - yesterdayMinutes
                            append(
                                when {
                                    delta < 0 -> "${screenTimeLabel(-delta)} less than yesterday"
                                    delta > 0 -> "${screenTimeLabel(delta)} more than yesterday"
                                    else -> "Same as yesterday"
                                }
                            )
                            append(" · ")
                        }
                        append(
                            todayRow?.let {
                                "${it.unlocks} unlocks · ${it.safeApps().size} apps"
                            } ?: "No data shared for today yet"
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (weekDays.isEmpty()) {
                    Text(
                        "No screen time in this range. It appears after the member " +
                            "turns sharing on, grants Usage Access and the phone uploads.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth().height(118.dp).padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        weekDays.forEach { day ->
                            val isToday = day.date == today
                            val parsed = day.date?.let { raw ->
                                runCatching { LocalDate.parse(raw) }.getOrNull()
                            }
                            Column(
                                Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text(
                                    screenTimeLabel(day.totalMinutes),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Box(
                                    Modifier.widthIn(max = 30.dp).fillMaxWidth()
                                        .height(
                                            (72f * day.totalMinutes / weekMaxMinutes)
                                                .coerceAtLeast(8f).dp
                                        )
                                        .clip(
                                            RoundedCornerShape(
                                                topStart = 8.dp,
                                                topEnd = 8.dp,
                                                bottomStart = 4.dp,
                                                bottomEnd = 4.dp
                                            )
                                        )
                                        .background(
                                            if (isToday) MaterialTheme.colorScheme.primary
                                            else tokens.primarySoft
                                        )
                                )
                                Text(
                                    parsed?.format(dayFormatter)
                                        ?: day.date?.takeLast(2) ?: "Day",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isToday) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                    if (days.size > weekDays.size) {
                        Text(
                            "Bars show the last ${weekDays.size} days of the " +
                                "${state.screenTimeRangeDays}-day range · " +
                                "${screenTimeLabel(rangeTotalMinutes)} in total",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Most used: tile, name, meter, right-aligned time and share.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "MOST USED",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (sharingOn && hasUsageAccess) "Auto-sync on" else "Auto-sync off",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (sharingOn && hasUsageAccess) {
                    tokens.infoText
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.clip(RoundedCornerShape(TandemRadii.pill))
                    .background(
                        if (sharingOn && hasUsageAccess) tokens.infoSoft else tokens.chip
                    )
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }
        if (topApps.isEmpty()) {
            TandemPanel(Modifier.fillMaxWidth()) {
                Text(
                    "No app usage recorded in this range.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(spacing.cardPadding)
                )
            }
        } else {
            TandemPanel(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(
                        horizontal = spacing.cardPadding,
                        vertical = 6.dp
                    )
                ) {
                    topApps.forEachIndexed { index, (name, minutes) ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val tileColors = when (index.mod(4)) {
                                0 -> tokens.primarySoft to
                                    (tokens.softText ?: MaterialTheme.colorScheme.primary)
                                1 -> tokens.amberSoft to tokens.amberText
                                2 -> tokens.chip to MaterialTheme.colorScheme.onSurfaceVariant
                                else -> tokens.infoSoft to tokens.infoText
                            }
                            Box(
                                Modifier.size(spacing.iconTile)
                                    .clip(RoundedCornerShape(TandemRadii.iconTile))
                                    .background(tileColors.first),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    name.trim().firstOrNull()?.uppercase() ?: "?",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tileColors.second
                                )
                            }
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    Modifier.fillMaxWidth().height(6.dp)
                                        .clip(RoundedCornerShape(TandemRadii.pill))
                                        .background(tokens.chip)
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(
                                                (minutes.toFloat() / maxAppMinutes)
                                                    .coerceIn(0f, 1f)
                                            )
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(TandemRadii.pill))
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    screenTimeLabel(minutes),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    "${(minutes * 100f / rangeTotalMinutes).toInt()}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        TandemSectionHeader(
            title = "Your sharing",
            subtitle = "Only this phone's usage, only while you keep it on"
        )
        OnboardingVisibilityNote(state)
        SharingSwitchRow(
            icon = Icons.Default.Schedule,
            title = "Share my screen time",
            subtitle = when {
                sharingOn && hasUsageAccess ->
                    "On — uploads today and yesterday a few times a day."
                sharingOn -> "On, but Usage Access is not granted yet."
                else -> "Off — nothing is read or uploaded."
            },
            checked = sharingOn,
            enabled = !state.loading && me != null,
            iconTint = tokens.amberText,
            iconContainer = tokens.amberSoft
        ) { enabled ->
            vm.setSharingConsent(consent?.locationEnabled == true, enabled)
            if (enabled) {
                ScreenTimeUploadWorker.enqueuePeriodic(context)
                ScreenTimeUploadWorker.enqueueNow(context)
            } else {
                ScreenTimeUploadWorker.cancel(context)
            }
        }
        if (!hasUsageAccess) {
            TandemPanel(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(spacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Android Usage Access is needed to read app usage on this phone. " +
                            "Grant it for TANDEM, then come back — you can revoke it in " +
                            "Android settings at any time and uploads stop.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(min = spacing.minTouchTarget)
                    ) { Text("Grant Usage Access") }
                }
            }
        } else {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val collected = withContext(Dispatchers.IO) {
                            ScreenTimeCollector.collectTodayAndYesterday(context)
                        }
                        if (collected.isNotEmpty()) vm.uploadScreenTimeNow(collected)
                    }
                },
                enabled = sharingOn && !state.loading,
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = spacing.minTouchTarget)
            ) { Text("Upload now") }
            Text(
                if (sharingOn) {
                    "Uploads happen automatically a few times a day while sharing " +
                        "is on — Upload now is only for an immediate refresh."
                } else {
                    "Turn sharing on to upload. Collecting only happens with your switch on."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        WhoCanSeeMe(state, "SCREEN_TIME")
    }
}
