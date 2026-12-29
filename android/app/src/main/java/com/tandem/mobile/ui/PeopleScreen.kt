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
 * Unified People view on the sharing contract: the member selector comes
 * from GET sharing/members and the detail from members/{id}/data, so
 * viewable vs denied is exactly what the server decided. Blocked members
 * stay selectable with the reason shown (not onboarded / no grant /
 * consent off) instead of disappearing. Read-only for members; the Master
 * Admin additionally gets per-item and clear-category delete controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeopleScreen(state: AppState, vm: AppViewModel) {
    val spacing = LocalTandemSpacing.current
    val me = state.sharingMe
    val isAdmin = state.role == "MASTER_ADMIN" || me?.masterAdmin == true
    val people = remember(state.sharingMembers, isAdmin) {
        buildPeople(state.sharingMembers, viewerIsMasterAdmin = isAdmin)
    }
    var selectedId by remember(state.accountId) { mutableStateOf<Long?>(null) }
    val selected = people.firstOrNull { it.userId == selectedId }
        ?: people.firstOrNull { !it.isSelf }
        ?: people.firstOrNull()
    LaunchedEffect(selected?.userId, selected?.viewableTypes, state.accountId) {
        selected?.let { vm.loadPeople(it) }
    }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    var pendingDelete by remember { mutableStateOf<AdminDeleteRequest?>(null) }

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
                        "As Master Admin you can view every member who completed " +
                            "sharing setup. Location and screen time stay blocked " +
                            "while a member's own switch is off, and members who " +
                            "have not finished setup are invisible until they do."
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

        if (me == null || people.isEmpty()) {
            TandemPanel(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(spacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Members could not be loaded yet, so nobody can be " +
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
                        "No other members yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isAdmin) {
                            "Add a member with an invitation from User " +
                                "Management, ask them to finish sharing setup " +
                                "on their phone, then reload."
                        } else {
                            "There are no other member accounts to show yet."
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
        val detailLoaded = state.peopleSubjectId == person.userId &&
            state.peopleData?.subject?.userId == person.userId
        if (!person.isSelf && person.viewableTypes.isEmpty()) {
            TandemPanel(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(spacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Why ${person.displayName} is not visible",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        peopleBlockedMessage(person),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (state.peopleLoading && state.peopleSubjectId == person.userId) {
            Text(
                "Loading ${person.displayName}'s shared data…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        state.peopleError?.takeIf {
            state.peopleSubjectId == person.userId
        }?.let { error ->
            TandemPanel(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(spacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Could not load shared data: $error",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(
                        onClick = { vm.loadPeople(person) },
                        modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                    ) { Text("Try again") }
                }
            }
        }

        sharingTypeKeys.forEach { type ->
            PeopleCategoryCard(
                person = person,
                type = type,
                state = state,
                isAdmin = isAdmin,
                detailLoaded = detailLoaded,
                nowMillis = nowMillis,
                onRetry = { vm.loadPeople(person) },
                onDelete = { pendingDelete = it }
            )
        }

        WhoCanSeeMe(state, null)
        if (isAdmin) {
            Text(
                "Share your own data with selected members, and clear any " +
                    "member's data by category, in User Management.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    AdminDeleteConfirmation(
        request = pendingDelete,
        loading = state.loading,
        onDismiss = { pendingDelete = null }
    ) { request ->
        pendingDelete = null
        vm.adminDeleteMemberData(
            request.subjectId, request.subjectName, request.category,
            request.itemId, request.itemLabel
        )
    }
}

@Composable
private fun PeopleCategoryCard(
    person: PeoplePerson,
    type: String,
    state: AppState,
    isAdmin: Boolean,
    detailLoaded: Boolean,
    nowMillis: Long,
    onRetry: () -> Unit,
    onDelete: (AdminDeleteRequest) -> Unit
) {
    val spacing = LocalTandemSpacing.current
    val access = person.accessFor(type)
    val data = state.peopleData?.takeIf { detailLoaded }
    // Calendar has no clear of its own (entries belong to tasks/planner);
    // every other category can be cleared by the admin, including
    // consent-off location/screen-time stored history.
    val canClear = canAdminModerate(isAdmin) && type != "CALENDAR"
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
                        CategoryAccess.NOT_ONBOARDED -> "Setup not finished"
                        CategoryAccess.LOCKED -> "Locked"
                        CategoryAccess.CONSENT_OFF -> "Paused by member"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when (access) {
                CategoryAccess.NOT_ONBOARDED,
                CategoryAccess.LOCKED,
                CategoryAccess.CONSENT_OFF -> Text(
                    peopleBlockedMessage(person, type),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> {
                    if (!detailLoaded || state.peopleLoading) {
                        Text(
                            "Loading…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (data == null || type in data.safeDeniedTypes()) {
                        // Server denied it after the selector loaded: explain
                        // from the freshest blocked reason, never show empty.
                        Text(
                            peopleBlockedMessage(person, type),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onRetry,
                            modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                        ) { Text("Reload") }
                    } else {
                        PeopleCategoryBody(
                            person, type, state, nowMillis, isAdmin, onDelete
                        )
                    }
                }
            }
            if (canClear) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (access == CategoryAccess.CONSENT_OFF ||
                            access == CategoryAccess.NOT_ONBOARDED
                        ) {
                            "Admin: stored ${sharingTypeLabel(type).lowercase()} " +
                                "history can still be deleted."
                        } else {
                            "Admin moderation"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            onDelete(
                                AdminDeleteRequest(
                                    subjectId = person.userId,
                                    subjectName = person.displayName,
                                    category = type,
                                    knownCount = knownCategoryCount(data, type)?.toLong()
                                )
                            )
                        },
                        enabled = !state.loading,
                        modifier = Modifier.heightIn(min = spacing.minTouchTarget)
                    ) {
                        Text(
                            "Delete all",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

/** Visible item count for the confirmation, when data is loaded. */
private fun knownCategoryCount(
    data: com.tandem.mobile.data.SharingMemberDataDto?,
    type: String
): Int? = when (type) {
    "LOCATION" -> if (data?.hasLocationData == true) 1 else null
    "SCREEN_TIME" -> data?.screenTime?.size
    "TASKS" -> data?.tasks?.size
    "PLANNER" -> data?.planner?.size
    "CALENDAR" -> data?.calendar?.size
    "FOCUS" -> data?.focus?.safeRecent()?.size
    "HABITS" -> data?.habits?.size
    else -> null
}

@Composable
private fun PeopleCategoryBody(
    person: PeoplePerson,
    type: String,
    state: AppState,
    nowMillis: Long,
    isAdmin: Boolean,
    onDelete: (AdminDeleteRequest) -> Unit
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val data = state.peopleData ?: return
    val canDeleteItems = canAdminModerate(isAdmin)
    fun itemDelete(category: String, itemId: String, label: String) {
        onDelete(
            AdminDeleteRequest(
                subjectId = person.userId,
                subjectName = person.displayName,
                category = category,
                itemId = itemId,
                itemLabel = label
            )
        )
    }
    when (type) {
        "LOCATION" -> {
            val point = data.location
            if (point == null) {
                Text(
                    "No location shared yet. ${person.displayName}'s phone may " +
                        "not have uploaded a fix, or location permission is " +
                        "still missing. Open Location for the live map.",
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
            val days = data.screenTime.orEmpty().sortedBy { it.date.orEmpty() }
            if (days.isEmpty()) {
                Text(
                    "No screen time shared yet. It appears after " +
                        "${person.displayName} grants Usage Access and their " +
                        "phone uploads.",
                    style = MaterialTheme.typography.bodyMedium, color = muted
                )
            } else {
                days.takeLast(7).forEach { day ->
                    PeopleItemRow(
                        text = "${day.date ?: "Day"}: " +
                            "${screenTimeLabel(day.totalMinutes)}" +
                            " · ${day.unlocks} unlocks",
                        canDelete = canDeleteItems && day.date != null,
                        loading = state.loading
                    ) {
                        itemDelete(
                            "SCREEN_TIME", day.date!!,
                            "screen time for ${day.date}"
                        )
                    }
                }
                days.lastOrNull()?.safeApps()
                    ?.sortedByDescending { it.minutes }?.take(5)?.forEach { app ->
                        Text(
                            "${app.safeName()} · ${screenTimeLabel(app.minutes)}",
                            style = MaterialTheme.typography.bodySmall, color = muted
                        )
                    }
            }
        }
        "TASKS" -> PeopleItems(
            items = data.tasks.orEmpty().map { task ->
                Triple(
                    "${task.title} · ${task.status.lowercase().replace('_', ' ')}" +
                        (task.deadline?.let { " · due $it" } ?: ""),
                    task.id.toString(),
                    task.title
                )
            },
            emptyText = "No tasks shared yet.",
            canDelete = canDeleteItems,
            loading = state.loading
        ) { itemId, label -> itemDelete("TASKS", itemId, label) }
        "PLANNER" -> PeopleItems(
            items = data.planner.orEmpty().map { item ->
                Triple(
                    "${item.title} · ${item.date}" +
                        (item.start?.let { " $it" } ?: "") +
                        (item.end?.let { "–$it" } ?: ""),
                    item.id.toString(),
                    item.title
                )
            },
            emptyText = "Nothing in today's planner.",
            canDelete = canDeleteItems,
            loading = state.loading
        ) { itemId, label -> itemDelete("PLANNER", itemId, label) }
        "CALENDAR" -> {
            val entries = data.calendar.orEmpty()
            if (entries.isEmpty()) {
                Text(
                    "Nothing in the next 7 days.",
                    style = MaterialTheme.typography.bodyMedium, color = muted
                )
            } else {
                entries.take(8).forEach { entry ->
                    val category = adminDeleteCategoryForCalendarEntry(entry.type)
                    PeopleItemRow(
                        text = "${entry.date ?: ""} · ${entry.safeTitle()}" +
                            (entry.start?.let { " $it" } ?: "") +
                            if (entry.allDay) " · all day" else "",
                        canDelete = canDeleteItems && category != null,
                        loading = state.loading
                    ) {
                        itemDelete(category!!, entry.id.toString(), entry.safeTitle())
                    }
                }
                if (entries.size > 8) {
                    Text(
                        "…and ${entries.size - 8} more",
                        style = MaterialTheme.typography.bodySmall, color = muted
                    )
                }
            }
        }
        "FOCUS" -> {
            val focus = data.focus
            val current = focus?.current
            when {
                focus == null -> Text(
                    "No focus sessions shared yet.",
                    style = MaterialTheme.typography.bodyMedium, color = muted
                )
                current != null -> {
                    PeopleItemRow(
                        text = "Focusing now · ${current.type.lowercase()} · " +
                            "${current.plannedSeconds / 60} min planned",
                        canDelete = canDeleteItems,
                        loading = state.loading
                    ) {
                        itemDelete(
                            "FOCUS", current.id.toString(),
                            current.taskTitle ?: "current focus session"
                        )
                    }
                    PeopleFocusRecent(person, state, canDeleteItems, onDelete)
                }
                focus.safeRecent().isEmpty() -> Text(
                    "No focus sessions shared yet.",
                    style = MaterialTheme.typography.bodyMedium, color = muted
                )
                else -> PeopleFocusRecent(person, state, canDeleteItems, onDelete)
            }
        }
        "HABITS" -> PeopleItems(
            items = data.habits.orEmpty().map { habit ->
                Triple(
                    "${habit.name} · ${habit.currentStreak} day streak · " +
                        "${habit.weekCount}/${habit.weeklyTarget} this week",
                    habit.id.toString(),
                    habit.name
                )
            },
            emptyText = "No habits shared yet.",
            canDelete = canDeleteItems,
            loading = state.loading
        ) { itemId, label -> itemDelete("HABITS", itemId, label) }
        else -> Text(
            "Shared with you.",
            style = MaterialTheme.typography.bodyMedium, color = muted
        )
    }
}

@Composable
private fun PeopleFocusRecent(
    person: PeoplePerson,
    state: AppState,
    canDelete: Boolean,
    onDelete: (AdminDeleteRequest) -> Unit
) {
    state.peopleData?.focus?.safeRecent()?.take(5)?.forEach { session ->
        PeopleItemRow(
            text = "${session.taskTitle ?: session.type} · " +
                "${session.elapsedSeconds / 60} min",
            canDelete = canDelete,
            loading = state.loading
        ) {
            onDelete(
                AdminDeleteRequest(
                    subjectId = person.userId,
                    subjectName = person.displayName,
                    category = "FOCUS",
                    itemId = session.id.toString(),
                    itemLabel = session.taskTitle ?: "focus session"
                )
            )
        }
    }
}

@Composable
private fun PeopleItems(
    items: List<Triple<String, String, String>>,
    emptyText: String,
    canDelete: Boolean,
    loading: Boolean,
    onDeleteItem: (String, String) -> Unit
) {
    if (items.isEmpty()) {
        Text(
            emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    items.take(8).forEach { (text, itemId, label) ->
        PeopleItemRow(text, canDelete, loading) { onDeleteItem(itemId, label) }
    }
    if (items.size > 8) {
        Text(
            "…and ${items.size - 8} more",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PeopleItemRow(
    text: String,
    canDelete: Boolean,
    loading: Boolean,
    onDelete: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        if (canDelete) {
            AdminDeleteItemButton(enabled = !loading, onClick = onDelete)
        }
    }
}
