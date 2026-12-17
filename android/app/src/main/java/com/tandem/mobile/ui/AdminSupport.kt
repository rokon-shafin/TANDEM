package com.tandem.mobile.ui

import com.tandem.mobile.data.AdminUserDto
import com.tandem.mobile.data.PermissionDto

internal enum class AdminUserFilter { ALL, ACTIVE, INACTIVE }

internal fun filterAdminUsers(users: List<AdminUserDto>, query: String, filter: AdminUserFilter): List<AdminUserDto> {
    val normalized = query.trim().lowercase()
    return users.filter { user ->
        val matchesQuery = normalized.isEmpty() || user.displayName.lowercase().contains(normalized) ||
            user.email.lowercase().contains(normalized) || user.role.lowercase().contains(normalized)
        matchesQuery && when (filter) {
            AdminUserFilter.ALL -> true
            AdminUserFilter.ACTIVE -> user.active
            AdminUserFilter.INACTIVE -> !user.active
        }
    }
}

internal fun updatePermission(permission: PermissionDto, action: String, enabled: Boolean): PermissionDto = when (action) {
    "View" -> permission.copy(view = enabled)
    "Create" -> permission.copy(create = enabled)
    "Edit" -> permission.copy(edit = enabled)
    "Delete" -> permission.copy(delete = enabled)
    else -> permission
}
