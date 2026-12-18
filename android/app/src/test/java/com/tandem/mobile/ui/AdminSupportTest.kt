package com.tandem.mobile.ui

import com.tandem.mobile.data.AdminUserDto
import com.tandem.mobile.data.PermissionDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminSupportTest {
    private val users = listOf(
        AdminUserDto(1, "admin@example.test", "Admin One", "MASTER_ADMIN", true, "UTC"),
        AdminUserDto(2, "active@example.test", "Active Member", "USER", true, "Asia/Dhaka"),
        AdminUserDto(3, "paused@example.test", "Paused Member", "USER", false, "UTC")
    )

    @Test fun userSearchMatchesNameEmailAndRoleAndStatusFiltersIndependently() {
        assertEquals(listOf(2L), filterAdminUsers(users, "ACTIVE@EXAMPLE", AdminUserFilter.ALL).map { it.id })
        assertEquals(listOf(2L), filterAdminUsers(users, "member", AdminUserFilter.ACTIVE).map { it.id })
        assertEquals(listOf(3L), filterAdminUsers(users, "", AdminUserFilter.INACTIVE).map { it.id })
        assertEquals(listOf(1L), filterAdminUsers(users, "master_admin", AdminUserFilter.ALL).map { it.id })
    }

    @Test fun permissionActionsRemainIndependent() {
        val initial = PermissionDto("TASKS_PROJECTS", "Tasks", view = false, create = true, edit = false, delete = true, provenance = "CANONICAL")
        val edited = updatePermission(initial, "Edit", true)
        assertTrue(edited.edit)
        assertFalse(edited.view)
        assertTrue(edited.create)
        assertTrue(edited.delete)
        assertEquals("CANONICAL", edited.provenance)
    }
}
