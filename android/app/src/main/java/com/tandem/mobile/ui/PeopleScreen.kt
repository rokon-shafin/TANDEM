package com.tandem.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Unified People view: pick a member, read the categories the Master Admin
 * granted you (viewer -> subject), with locked and consent-off categories
 * shown honestly instead of hidden. Read-only. The admin sees every
 * consented member; location/screen time stay blocked while that member's
 * own switch is off. Admin share-my-data controls live in User Management.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeopleScreen(state: AppState, vm: AppViewModel) {
    val spacing = LocalTandemSpacing.current
    val me = state.sharingMe
    val isAdmin = state.role == "MASTER_ADMIN" || me?.masterAdmin == true
    val people = remember(
        state.accountId, state.displayName, isAdmin, me,
        state.liveLocations, state.sharingPermissions
    ) {
        buildPeople(
            selfId = state.accountId,
            selfName = state.displayName,
            viewerIsMasterAdmin = isAdmin,
            canView = me?.safeCanView().orEmpty(),
            liveUserIds = state.liveLocations.associate { it.userId to it.safeName() },
            adminUsers = state.sharingPermissions?.safeUsers().orEmpty()
        )
    }
    var selectedId by remember(state.accountId) { mutableStateOf<Long?>(null) }
    val selected = people.firstOrNull { it.userId == selectedId }
        ?: people.firstOrNull { !it.isSelf }
        ?: people.firstOrNull()
    LaunchedEffect(selected?.userId, selected?.grantedTypes, state.accountId) {
        selected?.let { vm.loadPeople(it) }
    }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(
                start = spacing.pagePadding, end = spacing.pagePadding,
                top = 10.dp, bottom = spacing.pagePadding
            ),
        verticalArrangement = Arrangement.spacedBy(spacing.pageGap)
    ) {
        Box(Modifier.fillMaxWidth().padding(end = 150.dp, top = 2.dp, bottom = 2.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "SHARED WITH YOU",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "People",
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    if (isAdmin) {
                        "As Master Admin you can view members who completed sharing " +
                            "setup. Location and screen time stay blocked while a " +
                            "member's own switch is off."
                    } else {
                        "Only what the Master Admin shared with you, category by " +
                            "category. Locked categories are not shared with you."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        state.sharingError?.let { error ->
            TandemPanel(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(spacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(error, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(
                        onClick = { vm.refresh("People") },
                        modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                    ) { Text("Try again") }
                }
            }
        }

        if (me == null) {
            TandemPanel(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(spacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Sharing choices could not be loaded yet, so nobody can be " +
                            "shown. This does not mean nobody is sharing with you.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = { vm.refresh("People") },
                        modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                    ) { Text("Reload") }
                }
            }
            return@Column
        }

        if (people.none { !it.isSelf }) {
            TandemPanel(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(spacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Nobody is shared with you yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isAdmin) {
                            "No member accounts were returned. Add a member, ask them to " +
                                "finish sharing setup on their phone, then reload."
                        } else {
                            "The Master Admin has not granted you any member's data yet. " +
                                "Ask the admin to open User Management, Sharing access, " +
                                "pick you as viewer, and turn on the categories for the " +
                                "member you should see."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { vm.refresh("People") },
                        modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                    ) { Text("Reload") }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            people.forEach { person ->
                FilterChip(
                    selected = selected?.userId == person.userId,
                    onClick = { selectedId = person.userId },
                    label = {
                        Text(
                            person.displayName +
                                if (person.isSelf) " (you)"
                                else if (person.masterAdmin) " (admin)" else ""
                        )
                    },
                    modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                )
            }
        }

        val person = selected ?: return@Column
        val detailLoaded = state.peopleSubjectId == person.userId
        if (state.peopleLoading && detailLoaded) {
            Text(
                "Loading ${person.displayName}'s shared data…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        sharingTypeKeys.forEach { type ->
            PeopleCategoryCard(
                person = person,
                type = type,
                state = state,
                detailLoaded = detailLoaded,
                nowMillis = nowMillis,
                onRetry = { vm.loadPeople(person) }
            )
        }

        WhoCanSeeMe(state, null)
        if (isAdmin) {
            Text(
                "Share your own data with selected members in User Management, " +
                    "Sharing access, Share my data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PeopleCategoryCard(
    person: PeoplePerson,
    type: String,
    state: AppState,
    detailLoaded: Boolean,
    nowMillis: Long,
    onRetry: () -> Unit
) {
    val spacing = LocalTandemSpacing.current
    val access = person.accessFor(type)
    TandemPanel(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier.size(spacing.iconTile)
                        .clip(RoundedCornerShape(TandemRadii.iconTile))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        markerInitials(person.displayName),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text(
                    sharingTypeLabel(type),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    when (access) {
                        CategoryAccess.SELF -> "Yours"
                        CategoryAccess.ALLOWED -> "Shared with you"
                        CategoryAccess.LOCKED -> "Locked"
                        CategoryAccess.CONSENT_OFF -> "Paused by member"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when (access) {
                CategoryAccess.LOCKED -> Text(
                    "Not shared with you. The Master Admin can grant this in " +
                        "User Management, Sharing access.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CategoryAccess.CONSENT_OFF -> Text(
                    "${person.displayName} has turned ${sharingTypeLabel(type).lowercase()} " +
                        "sharing off on their phone, so it is blocked even for the admin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> {
                    val error = if (detailLoaded) state.peopleErrors[type] else null
                    if (error != null) {
                        Text(
                            "Could not load: $error",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        OutlinedButton(
                            onClick = onRetry,
                            modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                        ) { Text("Try again") }
                    } else if (!detailLoaded || state.peopleLoading) {
                        Text(
                            "Loading…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        PeopleCategoryBody(person, type, state, nowMillis)
                    }
                }
            }
        }
    }
}

@Composable
private fun PeopleCategoryBody(
    person: PeoplePerson,
    type: String,
    state: AppState,
    nowMillis: Long
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when (type) {
        "LOCATION" -> {
            val point = state.liveLocations.firstOrNull { it.userId == person.userId }
            if (point == null) {
                Text(
                    "No location shared yet. ${person.displayName} may not have finished " +
                        "setup, may have paused, or their phone has not uploaded a fix. " +
                        "Open Location for the live map.",
                    style = MaterialTheme.typography.bodyMedium, color = muted
                )
            } else {
                val recordedAt = parseRecordedAtMillis(point.recordedAt)
                Text(
                    buildString {
                        append(
                            if (isLocationStale(recordedAt, nowMillis)) "Not live · "
                            else "Live · "
                        )
                        append(lastSeenLabel(recordedAt, nowMillis))
                        point.accuracyMeters?.let { append(" · ±${it.toInt()} m") }
                        point.batteryPercent?.let { append(" · battery $it%") }
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Open Location for the map, trail and directions.",
                    style = MaterialTheme.typography.bodySmall, color = muted
                )
            }
        }
        "SCREEN_TIME" -> {
            val days = state.peopleScreenTime.sortedBy { it.date.orEmpty() }
            val today = days.lastOrNull()
            if (today == null) {
                Text(
                    "No screen time shared yet. It appears after ${person.displayName} " +
                        "finishes setup, grants Usage Access and their phone uploads.",
                    style = MaterialTheme.typography.bodyMedium, color = muted
                )
            } else {
                Text(
                    "Latest day ${today.date ?: ""}: ${screenTimeLabel(today.totalMinutes)}" +
                        " · ${today.unlocks} unlocks",
                    style = MaterialTheme.typography.bodyMedium
                )
                today.safeApps().sortedByDescending { it.minutes }.take(5).forEach { app ->
                    Text(
                        "${app.safeName()} · ${screenTimeLabel(app.minutes)}",
                        style = MaterialTheme.typography.bodySmall, color = muted
                    )
                }
            }
        }
        "TASKS" -> PeopleLines(
            state.peopleTasks.map {
                "${it.title} · ${it.status.lowercase().replace('_', ' ')}" +
                    (it.deadline?.let { deadline -> " · due $deadline" } ?: "")
            },
            "No tasks shared yet."
        )
        "PLANNER" -> PeopleLines(
            state.peoplePlanner.map {
                "${it.title} · ${it.date}" +
                    (it.start?.let { start -> " $start" } ?: "") +
                    (it.end?.let { end -> "–$end" } ?: "")
            },
            "Nothing in today's planner."
        )
        "CALENDAR" -> PeopleLines(
            state.peopleCalendar.map {
                "${it.date} · ${it.title}" +
                    (it.start?.let { start -> " $start" } ?: "")
            },
            "Nothing in the next 7 days."
        )
        "FOCUS" -> {
            val focus = state.peopleFocus
            val current = focus?.current
            when {
                current != null -> Text(
                    "Focusing now · ${current.type.lowercase()} · " +
                        "${current.plannedSeconds / 60} min planned",
                    style = MaterialTheme.typography.bodyMedium
                )
                focus == null || focus.recent.isEmpty() -> Text(
                    "No focus sessions shared yet.",
                    style = MaterialTheme.typography.bodyMedium, color = muted
                )
                else -> PeopleLines(
                    focus.recent.take(5).map {
                        "${it.taskTitle ?: it.type} · ${it.elapsedSeconds / 60} min"
                    },
                    "No focus sessions shared yet."
                )
            }
        }
        "HABITS" -> PeopleLines(
            state.peopleHabits.map {
                "${it.name} · ${it.currentStreak} day streak · ${it.weekCount}/${it.weeklyTarget} this week"
            },
            "No habits shared yet."
        )
        else -> Text(
            "Shared with you.",
            style = MaterialTheme.typography.bodyMedium, color = muted
        )
    }
}

@Composable
private fun PeopleLines(lines: List<String>, emptyText: String) {
    if (lines.isEmpty()) {
        Text(
            emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        lines.take(8).forEach { line ->
            Text(line, style = MaterialTheme.typography.bodyMedium)
        }
        if (lines.size > 8) {
            Text(
                "…and ${lines.size - 8} more",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
