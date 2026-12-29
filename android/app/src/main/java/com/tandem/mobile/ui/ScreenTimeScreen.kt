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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
 * Screen-time sharing screen: subject chips (you plus members who granted
 * you SCREEN_TIME), 1/7/30-day ranges, today's total, per-day bars and top
 * apps. Your own section carries the consent switch, the Usage Access grant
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
        if (resumeTick > 0) vm.refreshSharingMe()
    }
    val hasUsageAccess = remember(resumeTick) { SharingPermissions.hasUsageAccess(context) }

    val me = state.sharingMe
    val consent = me?.safeConsent()
    val sharingOn = consent?.screenTimeEnabled == true
    val selfId = state.accountId
    val subjectId = state.screenTimeSubjectId ?: selfId
    val subjects = remember(me, selfId, state.displayName) {
        val people = linkedMapOf<Long, String>()
        if (selfId != null) people[selfId] = state.displayName.ifBlank { "You" }
        me?.safeCanView()
            ?.filter { "SCREEN_TIME" in it.safeTypes() }
            ?.forEach { people.putIfAbsent(it.userId, it.safeName()) }
        people.entries.map { it.key to it.value }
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
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE d MMM") }

    Column(
        Modifier.fillMaxSize().statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(rememberTandemHeroBrush())
                .padding(start = 18.dp, end = 150.dp, top = 14.dp, bottom = 14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "SCREEN TIME",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.82f)
                )
                Text(
                    "Screen time",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    if (sharingOn) "Sharing on · pause any time"
                    else "Sharing off · your usage stays on this phone",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f)
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            subjects.forEach { (userId, name) ->
                FilterChip(
                    selected = subjectId == userId,
                    onClick = { vm.loadScreenTime(userId, state.screenTimeRangeDays) },
                    label = { Text(name + if (userId == selfId) " (you)" else "") }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 7, 30).forEach { range ->
                FilterChip(
                    selected = state.screenTimeRangeDays == range,
                    onClick = {
                        subjectId?.let { vm.loadScreenTime(it, range) }
                    },
                    label = { Text(if (range == 1) "Today" else "$range days") }
                )
            }
            OutlinedButton(onClick = {
                subjectId?.let { vm.loadScreenTime(it, state.screenTimeRangeDays) }
            }) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Text(" Refresh")
            }
        }

        TandemStatCard(
            label = if (subjectId == selfId) "Your screen time today" else "Screen time today",
            value = screenTimeLabel(todayRow?.totalMinutes ?: 0),
            sublabel = todayRow?.let {
                "${it.unlocks} unlocks · ${it.safeApps().size} apps"
            } ?: "No data shared for today yet"
        )

        TandemSectionHeader(
            title = "Per day",
            subtitle = "Total foreground time each day"
        )
        if (days.isEmpty()) {
            TandemPanel(Modifier.fillMaxWidth()) {
                Text(
                    "No screen time in this range. It appears after the member " +
                        "turns sharing on, grants Usage Access and the phone uploads.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(LocalTandemSpacing.current.cardPadding)
                )
            }
        } else {
            TandemPanel(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    days.forEach { day ->
                        val label = day.date?.let { raw ->
                            runCatching { LocalDate.parse(raw).format(dateFormatter) }
                                .getOrDefault(raw)
                        } ?: "Day"
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    screenTimeLabel(day.totalMinutes) +
                                        " · ${day.unlocks} unlocks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box(
                                Modifier.fillMaxWidth().height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(
                                            (day.totalMinutes.toFloat() / maxDayMinutes)
                                                .coerceIn(0f, 1f)
                                        )
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                }
            }
        }

        TandemSectionHeader(
            title = "Top apps",
            subtitle = "Across the selected range"
        )
        if (topApps.isEmpty()) {
            TandemPanel(Modifier.fillMaxWidth()) {
                Text(
                    "No app usage recorded in this range.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(LocalTandemSpacing.current.cardPadding)
                )
            }
        } else {
            TandemPanel(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    topApps.forEach { (name, minutes) ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    screenTimeLabel(minutes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box(
                                Modifier.fillMaxWidth().height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(
                                            (minutes.toFloat() / maxAppMinutes).coerceIn(0f, 1f)
                                        )
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.tertiary)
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
            enabled = !state.loading && me != null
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
                    Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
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
            ) { Text("Upload now") }
            if (!sharingOn) {
                Text(
                    "Turn sharing on to upload. Collecting only happens with your switch on.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        WhoCanSeeMe(state, "SCREEN_TIME")
    }
}
