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
    val knownCount: Int? = null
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
                        request.itemLabel, request.knownCount
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (request.category == "LOCATION" ||
                    request.category == "SCREEN_TIME"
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
 * User Management moderation: pick any member, clear a whole category of
 * their data. Individual items delete from People. Consent-off location /
 * screen time can still be cleared here — viewing stays blocked, stored
 * history does not have to stay.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdminModerationSection(state: AppState, vm: AppViewModel) {
    if (!canAdminModerate(state.role == "MASTER_ADMIN")) return
    val spacing = LocalTandemSpacing.current
    var subjectId by remember(state.users.map { it.id }) {
        mutableStateOf(
            state.users.firstOrNull { it.role != "MASTER_ADMIN" }?.id
                ?: state.users.firstOrNull()?.id
        )
    }
    var pending by remember { mutableStateOf<AdminDeleteRequest?>(null) }
    val subject = state.users.firstOrNull { it.id == subjectId }

    TandemSectionHeader(
        title = "Member data (admin)",
        subtitle = "As Master Admin you can permanently delete any member's " +
            "data, category by category. Delete single items from People. " +
            "Calendar entries belong to tasks/planner, so clear those " +
            "categories. A category the server does not support reports an " +
            "error instead of pretending to delete."
    )
    if (state.users.isEmpty()) {
        Text(
            "No member accounts loaded yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        state.users.forEach { user ->
            FilterChip(
                selected = subjectId == user.id,
                onClick = { subjectId = user.id },
                label = {
                    Text(
                        user.displayName +
                            if (user.role == "MASTER_ADMIN") " (admin)" else ""
                    )
                },
                modifier = Modifier.heightIn(min = spacing.minTouchTarget)
            )
        }
    }
    if (subject == null) return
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
                "Each button asks for confirmation first. Deleting is " +
                    "permanent; the account, invitations, module access and " +
                    "sharing grants stay as they are.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            adminDataCategories.forEach { category ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        adminDataCategoryLabel(category),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            pending = AdminDeleteRequest(
                                subjectId = subject.id,
                                subjectName = subject.displayName,
                                category = category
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
