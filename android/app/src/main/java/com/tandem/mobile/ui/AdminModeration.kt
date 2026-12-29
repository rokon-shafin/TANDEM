package com.tandem.mobile.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** A pending admin delete, confirmed in [AdminDeleteConfirmation]. */
internal data class AdminDeleteRequest(
    val subjectId: Long,
    val subjectName: String,
    val category: String,
    val itemId: String? = null,
    val itemLabel: String? = null,
    val knownCount: Long? = null,
    /** True when [knownCount] is the server's exact count (Member data),
     *  false when it is only what People currently shows. */
    val exactCount: Boolean = false
)

/**
 * Irreversible-delete confirmation naming the member, category and count
 * when known. Only ever composed for the Master Admin.
 */
@Composable
internal fun AdminDeleteConfirmation(
    request: AdminDeleteRequest?,
    loading: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (AdminDeleteRequest) -> Unit
) {
    if (request == null) return
    TandemPopup(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (request.itemLabel != null) {
                    "Delete this item?"
                } else {
                    "Delete all ${adminDataCategoryLabel(request.category).lowercase()}?"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    adminDeleteConfirmationText(
                        request.subjectName, request.category,
                        request.itemLabel, request.knownCount,
                        request.exactCount
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (adminDataCategoryKey(request.category) == "location" ||
                    adminDataCategoryKey(request.category) == "screen-time"
                ) {
                    Text(
                        "This deletes stored history even while the member's " +
                            "sharing switch is off and you cannot view it. " +
                            "It does not turn their sharing on or off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(request) },
                enabled = !loading,
                modifier = Modifier.heightIn(
                    min = LocalTandemSpacing.current.minTouchTarget
                )
            ) { Text("Delete permanently") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(
                    min = LocalTandemSpacing.current.minTouchTarget
                )
            ) { Text("Cancel") }
        }
    )
}

/** Small per-item delete button; admin-only at the call site. */
@Composable
internal fun AdminDeleteItemButton(
    enabled: Boolean,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(
            min = LocalTandemSpacing.current.minTouchTarget
        )
    ) {
        Text("Delete", color = MaterialTheme.colorScheme.error)
    }
}

/**
 * User Management moderation: pick a member, see the server's exact count
 * for every supported category, clear a whole category. Individual items
 * delete from People. Consent-off location / screen time can still be
 * cleared here — viewing stays blocked, stored history does not have to
 * stay.
 *
 * Master Admin accounts are never offered as delete subjects: the server
 * protects Master Admin data from these endpoints (403), so listing the
 * admin would only offer a delete that always fails.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdminModerationSection(state: AppState, vm: AppViewModel) {
    if (!canAdminModerate(state.role == "MASTER_ADMIN")) return
    val spacing = LocalTandemSpacing.current
    val subjects = state.users.filter {
        canAdminDeleteSubject(
            viewerIsMasterAdmin = true,
            subjectIsMasterAdmin = it.role == "MASTER_ADMIN"
        )
    }
    var subjectId by remember(subjects.map { it.id }) {
        mutableStateOf(subjects.firstOrNull()?.id)
    }
    var pending by remember { mutableStateOf<AdminDeleteRequest?>(null) }
    val subject = subjects.firstOrNull { it.id == subjectId }

    LaunchedEffect(subject?.id) {
        subject?.let { vm.loadAdminDataCounts(it.id) }
    }

    TandemSectionHeader(
        title = "Member data (admin)",
        subtitle = "As Master Admin you can permanently delete a member's " +
            "data, category by category, with the exact server count shown " +
            "before you confirm. Delete single items from People. There " +
            "is no separate Calendar category: calendar entries are " +
            "derived from tasks, planner, goals and routines, so clearing " +
            "those categories clears the calendar."
    )
    Text(
        "Master Admin accounts are not listed here: Master Admin data " +
            "cannot be cleared or deleted through moderation, not even " +
            "by the Master Admin themself.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (state.users.isEmpty()) {
        Text(
            "No member accounts loaded yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    if (subjects.isEmpty()) {
        Text(
            "No deletable member accounts yet. Add a member account to " +
                "moderate their data here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        subjects.forEach { user ->
            FilterChip(
                selected = subjectId == user.id,
                onClick = { subjectId = user.id },
                label = { Text(user.displayName) },
                modifier = Modifier.heightIn(min = spacing.minTouchTarget)
            )
        }
    }
    if (subject == null) return
    val countsLoaded = state.adminDataCountsSubjectId == subject.id &&
        !state.adminDataCountsLoading &&
        state.adminDataCountsError == null
    TandemPanel(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Delete ${subject.displayName}'s data",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Counts are the exact numbers stored on the server. Each " +
                    "button asks for confirmation first, naming that count. " +
                    "Deleting is permanent; the account, invitations, " +
                    "module access and sharing grants stay as they are.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            when {
                state.adminDataCountsSubjectId != subject.id ||
                    state.adminDataCountsLoading -> Text(
                    "Loading exact counts…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                state.adminDataCountsError != null -> {
                    Text(
                        "Exact counts could not be loaded, so deleting is " +
                            "paused here: ${state.adminDataCountsError}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(
                        onClick = { vm.loadAdminDataCounts(subject.id) },
                        modifier = Modifier.heightIn(
                            min = spacing.minTouchTarget
                        )
                    ) { Text("Reload counts") }
                }
            }
            adminDataCategories.forEach { category ->
                val count = if (countsLoaded) {
                    state.adminDataCounts[category] ?: 0L
                } else {
                    null
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            adminDataCategoryLabel(category),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            count?.let { "$it item(s)" } ?: "Count not loaded",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (count != null) {
                                pending = AdminDeleteRequest(
                                    subjectId = subject.id,
                                    subjectName = subject.displayName,
                                    category = category,
                                    knownCount = count,
                                    exactCount = true
                                )
                            }
                        },
                        enabled = !state.loading && count != null && count > 0L,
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
    AdminDeleteConfirmation(
        request = pending,
        loading = state.loading,
        onDismiss = { pending = null }
    ) { request ->
        pending = null
        vm.adminDeleteMemberData(
            request.subjectId, request.subjectName, request.category
        )
    }
}
