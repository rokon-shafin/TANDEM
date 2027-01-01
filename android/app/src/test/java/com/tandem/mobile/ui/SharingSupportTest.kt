package com.tandem.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharingSupportTest {
    private val home = GeoPoint(23.8103, 90.4125)

    @Test fun firstFixAlwaysUploads() {
        assertTrue(shouldUploadLocation(null, home, 1_000L))
    }

    @Test fun stationaryFixWaitsForHeartbeat() {
        val last = UploadedPoint(home, 0L)
        assertFalse(shouldUploadLocation(last, home, 30_000L))
        assertTrue(shouldUploadLocation(last, home, 60_000L))
    }

    @Test fun movementUploadsAfterTenSecondsAndFifteenMetres() {
        val last = UploadedPoint(home, 0L)
        val moved = GeoPoint(home.latitude + 0.0003, home.longitude)
        assertTrue(distanceMeters(home, moved) > 15.0)
        assertFalse(shouldUploadLocation(last, moved, 5_000L))
        assertTrue(shouldUploadLocation(last, moved, 10_000L))
        val barelyMoved = GeoPoint(home.latitude + 0.00005, home.longitude)
        assertFalse(shouldUploadLocation(last, barelyMoved, 20_000L))
    }

    @Test fun interpolationClampsFraction() {
        val target = GeoPoint(24.0, 91.0)
        assertEquals(home, interpolateGeoPoint(home, target, -1f))
        assertEquals(target, interpolateGeoPoint(home, target, 2f))
        val middle = interpolateGeoPoint(home, target, 0.5f)
        assertEquals((home.latitude + target.latitude) / 2, middle.latitude, 0.000001)
    }

    @Test fun staleAndLastSeenLabels() {
        val now = 1_000_000_000L
        assertTrue(isLocationStale(null, now))
        assertFalse(isLocationStale(now - 60_000L, now))
        assertTrue(isLocationStale(now - 10 * 60_000L, now))
        assertEquals("Just now", lastSeenLabel(now - 5_000L, now))
        assertEquals("5 min ago", lastSeenLabel(now - 5 * 60_000L, now))
        assertEquals("2 hours ago", lastSeenLabel(now - 2 * 3_600_000L, now))
        assertEquals("No location yet", lastSeenLabel(null, now))
    }

    @Test fun recordedAtParsingRejectsGarbage() {
        assertEquals(
            0L,
            parseRecordedAtMillis("1970-01-01T00:00:00Z")
        )
        assertEquals(null, parseRecordedAtMillis("not-a-date"))
        assertEquals(null, parseRecordedAtMillis(null))
        assertEquals(null, parseRecordedAtMillis(" "))
    }

    @Test fun trailSimplificationKeepsEndsAndDropsClosePoints() {
        val points = (0..10).map { GeoPoint(home.latitude + it * 0.00005, home.longitude) }
        val simplified = simplifyTrail(points, minSpacingMeters = 20.0)
        assertEquals(points.first(), simplified.first())
        assertEquals(points.last(), simplified.last())
        assertTrue(simplified.size < points.size)
        assertEquals(points.take(2), simplifyTrail(points.take(2)))
    }

    @Test fun markerInitialsAndDirectionsUris() {
        assertEquals("RS", markerInitials("Rokon Shafin"))
        assertEquals("R", markerInitials("Rokon"))
        assertEquals("?", markerInitials("  "))
        assertEquals(
            "google.navigation:q=23.8103,90.4125",
            directionsNavigationUri(23.8103, 90.4125)
        )
        assertTrue(directionsGeoUri(1.0, 2.0, "Home").startsWith("geo:1.0,2.0"))
        assertTrue(directionsWebUri(1.0, 2.0).contains("destination=1.0,2.0"))
    }

    @Test fun usageAggregationClipsToDayAndCountsUnlocks() {
        val dayStart = 1_000_000L
        val dayEnd = dayStart + 86_400_000L
        val events = listOf(
            // Already foreground before midnight, paused 30 min into the day.
            UsageEventSample("app.a", USAGE_EVENT_RESUMED, dayStart - 600_000L),
            UsageEventSample("app.a", USAGE_EVENT_PAUSED, dayStart + 1_800_000L),
            // Normal 10-minute session.
            UsageEventSample("app.b", USAGE_EVENT_RESUMED, dayStart + 3_600_000L),
            UsageEventSample("app.b", USAGE_EVENT_PAUSED, dayStart + 4_200_000L),
            // Launcher is denied even with a long session.
            UsageEventSample("launcher", USAGE_EVENT_RESUMED, dayStart),
            UsageEventSample("launcher", USAGE_EVENT_PAUSED, dayStart + 7_200_000L),
            // Still open at day end: clipped to the window.
            UsageEventSample("app.c", USAGE_EVENT_RESUMED, dayEnd - 300_000L),
            UsageEventSample("", USAGE_EVENT_KEYGUARD_HIDDEN, dayStart + 100L),
            UsageEventSample("", USAGE_EVENT_KEYGUARD_HIDDEN, dayStart + 200L),
            UsageEventSample("", USAGE_EVENT_KEYGUARD_HIDDEN, dayStart - 100L)
        )
        val result = aggregateUsage(events, dayStart, dayEnd, setOf("launcher"))
        assertEquals(1_800_000L, result.foregroundMillisByPackage["app.a"])
        assertEquals(600_000L, result.foregroundMillisByPackage["app.b"])
        assertEquals(300_000L, result.foregroundMillisByPackage["app.c"])
        assertFalse(result.foregroundMillisByPackage.containsKey("launcher"))
        assertEquals(2, result.unlocks)
    }

    @Test fun usageAggregationIgnoresDuplicateResumesAndOrphanPauses() {
        val events = listOf(
            UsageEventSample("app.a", USAGE_EVENT_PAUSED, 100L),
            UsageEventSample("app.a", USAGE_EVENT_RESUMED, 200L),
            UsageEventSample("app.a", USAGE_EVENT_RESUMED, 300L),
            UsageEventSample("app.a", USAGE_EVENT_PAUSED, 800L)
        )
        val result = aggregateUsage(events, 0L, 10_000L, emptySet())
        assertEquals(600L, result.foregroundMillisByPackage["app.a"])
    }

    @Test fun screenTimeLabelsAndMinutes() {
        assertEquals(0, usageMinutes(0L))
        assertEquals(1, usageMinutes(45_000L))
        assertEquals(2, usageMinutes(90_000L))
        assertEquals("0m", screenTimeLabel(0))
        assertEquals("45m", screenTimeLabel(45))
        assertEquals("2h", screenTimeLabel(120))
        assertEquals("2h 15m", screenTimeLabel(135))
    }

    @Test fun sharingTypesCoverTheMatrix() {
        assertEquals(
            listOf("LOCATION", "SCREEN_TIME", "TASKS", "GOALS", "PLANNER", "CALENDAR", "ROUTINE", "JOURNAL", "HABITS", "FOCUS", "TIME_TRACKING", "LEARNING", "KNOWLEDGE", "CHALLENGES", "WEEKLY_PLAN", "DAILY_REVIEW", "ACHIEVEMENTS"),
            sharingTypeKeys
        )
        assertEquals("Live location", sharingTypeLabel("LOCATION"))
        assertEquals("Screen time", sharingTypeLabel("SCREEN_TIME"))
    }

    @Test fun onboardingShowsOncePerAccountOnThisDevice() {
        assertTrue(shouldShowSharingOnboarding(true, 7L, 7L, false))
        assertFalse(shouldShowSharingOnboarding(true, 7L, 7L, true))
        // Another account's sharing/me must never trigger or satisfy it.
        assertFalse(shouldShowSharingOnboarding(true, 8L, 7L, false))
        assertFalse(shouldShowSharingOnboarding(false, 7L, 7L, false))
        assertFalse(shouldShowSharingOnboarding(true, null, null, false))
        assertEquals(OnboardingStep.AGREEMENT, onboardingSteps.last())
    }

    private fun member(
        id: Long,
        name: String,
        masterAdmin: Boolean = false,
        self: Boolean = false,
        onboarded: Boolean = true,
        viewable: List<String> = emptyList(),
        granted: List<String> = emptyList(),
        blocked: String? = null
    ) = com.tandem.mobile.data.SharingMemberDto(
        userId = id, displayName = name, masterAdmin = masterAdmin,
        self = self, onboardingCompleted = onboarded,
        viewableTypes = viewable, grantedTypes = granted,
        blockedReason = blocked
    )

    @Test fun peopleFromMembersViewableGrantedAndBlockedReasons() {
        val people = buildPeople(
            members = listOf(
                member(1L, "Me", self = true, viewable = sharingTypeKeys),
                // Granted LOCATION+TASKS but location switch off: server
                // viewable excludes LOCATION, granted keeps it.
                member(
                    2L, "Member",
                    viewable = listOf("TASKS"),
                    granted = listOf("LOCATION", "TASKS")
                ),
                member(3L, "New", onboarded = false, blocked = "NOT_ONBOARDED"),
                member(4L, "Other", blocked = "NO_GRANT")
            ),
            viewerIsMasterAdmin = false
        )
        assertEquals(listOf(1L, 2L, 3L, 4L), people.map { it.userId })
        val grantedMember = people.first { it.userId == 2L }
        assertEquals(CategoryAccess.CONSENT_OFF, grantedMember.accessFor("LOCATION"))
        assertEquals(CategoryAccess.ALLOWED, grantedMember.accessFor("TASKS"))
        assertEquals(CategoryAccess.LOCKED, grantedMember.accessFor("PLANNER"))
        assertFalse(grantedMember.canRead("LOCATION"))
        assertTrue(people.first().canRead("HABITS"))
        val notOnboarded = people.first { it.userId == 3L }
        assertEquals(
            CategoryAccess.NOT_ONBOARDED, notOnboarded.accessFor("TASKS")
        )
        assertTrue(
            peopleBlockedMessage(notOnboarded)
                .contains("has not completed sharing setup")
        )
        val noGrant = people.first { it.userId == 4L }
        assertEquals(CategoryAccess.LOCKED, noGrant.accessFor("TASKS"))
        assertTrue(
            peopleBlockedMessage(noGrant).contains("has not granted you")
        )
        assertTrue(
            peopleBlockedMessage(grantedMember, "LOCATION")
                .contains("turned live location sharing off")
        )
    }

    @Test fun adminSeesOnboardedMembersButConsentOffAndNotOnboardedBlock() {
        val people = buildPeople(
            members = listOf(
                member(1L, "Admin", masterAdmin = true, self = true),
                // Admin viewer: module types viewable, screen time consent
                // off, location on. No grants needed or reported.
                member(
                    2L, "Member",
                    viewable = listOf(
                        "LOCATION", "TASKS", "PLANNER", "CALENDAR",
                        "FOCUS", "HABITS"
                    )
                ),
                member(3L, "New", onboarded = false, blocked = "NOT_ONBOARDED")
            ),
            viewerIsMasterAdmin = true
        )
        val onboarded = people.first { it.userId == 2L }
        assertEquals(CategoryAccess.ALLOWED, onboarded.accessFor("LOCATION"))
        assertEquals(CategoryAccess.CONSENT_OFF, onboarded.accessFor("SCREEN_TIME"))
        assertEquals(CategoryAccess.ALLOWED, onboarded.accessFor("CALENDAR"))
        val notOnboarded = people.first { it.userId == 3L }
        assertEquals(
            CategoryAccess.NOT_ONBOARDED, notOnboarded.accessFor("CALENDAR")
        )
        assertEquals(
            CategoryAccess.NOT_ONBOARDED, notOnboarded.accessFor("LOCATION")
        )
    }

    @Test fun adminAsSubjectNeedsGrantPlusOwnConsent() {
        val people = buildPeople(
            members = listOf(
                member(1L, "Me", self = true),
                // Admin subject, not onboarded flag irrelevant: TASKS
                // granted+viewable, LOCATION granted but admin switch off.
                member(
                    2L, "Admin", masterAdmin = true, onboarded = false,
                    viewable = listOf("TASKS"),
                    granted = listOf("LOCATION", "TASKS")
                )
            ),
            viewerIsMasterAdmin = false
        )
        val admin = people.first { it.userId == 2L }
        assertEquals(CategoryAccess.ALLOWED, admin.accessFor("TASKS"))
        assertEquals(CategoryAccess.CONSENT_OFF, admin.accessFor("LOCATION"))
        assertEquals(CategoryAccess.LOCKED, admin.accessFor("HABITS"))
    }

    @Test fun matrixLookupEffectiveAndNotesKeepDirection() {
        val rows = listOf(
            com.tandem.mobile.data.SharingPermissionDto(
                2L, 3L, "LOCATION", allowed = true, effectiveAllowed = false
            ),
            com.tandem.mobile.data.SharingPermissionDto(
                3L, 2L, "LOCATION", allowed = false, effectiveAllowed = true
            )
        )
        assertTrue(sharingGrantAllowed(rows, 2L, 3L, "LOCATION"))
        assertFalse(sharingEffectiveAllowed(rows, 2L, 3L, "LOCATION"))
        assertFalse(sharingGrantAllowed(rows, 3L, 2L, "LOCATION"))
        assertTrue(sharingEffectiveAllowed(rows, 3L, 2L, "LOCATION"))
        assertFalse(sharingGrantAllowed(rows, 2L, 3L, "TASKS"))

        val admin = com.tandem.mobile.data.SharingUserDto(
            1L, "Admin", masterAdmin = true, onboardingCompleted = true,
            locationEnabled = true, screenTimeEnabled = true
        )
        val memberUser = com.tandem.mobile.data.SharingUserDto(
            2L, "Member", onboardingCompleted = true,
            locationEnabled = false, screenTimeEnabled = true
        )
        val newUser = com.tandem.mobile.data.SharingUserDto(
            3L, "New", onboardingCompleted = false
        )
        // Granted but consent off.
        assertTrue(
            matrixCellNote(memberUser, memberUser, "LOCATION", true, false)!!
                .contains("location switch is off")
        )
        // Granted but subject not onboarded.
        assertTrue(
            matrixCellNote(memberUser, newUser, "TASKS", true, false)!!
                .contains("has not completed sharing setup")
        )
        // Admin viewer effective without a grant.
        assertTrue(
            matrixCellNote(admin, memberUser, "TASKS", false, true)!!
                .contains("without a grant")
        )
        assertEquals(
            "Visible now.",
            matrixCellNote(memberUser, memberUser, "TASKS", true, true)
        )
        assertEquals(
            null,
            matrixCellNote(memberUser, memberUser, "TASKS", false, false)
        )
        // Save notices never overclaim.
        assertTrue(
            sharingPermissionNotice("Viewer", "Member", "TASKS", true, false)
                .contains("cannot see it yet")
        )
        assertTrue(
            sharingPermissionNotice("Admin", "Member", "TASKS", false, true)
                .contains("can still view it as Master Admin")
        )
        assertTrue(
            sharingPermissionNotice("Viewer", "Member", "TASKS", false, false)
                .contains("can no longer view")
        )
    }

    @Test fun whoCanSeeMeAndEmptyReasons() {
        val grouped = whoCanSeeMe(
            listOf(
                com.tandem.mobile.data.SharingPersonTypesDto(
                    2L, "Viewer", listOf("TASKS", "LOCATION")
                )
            )
        )
        assertEquals(listOf("Viewer" to listOf("LOCATION", "TASKS")), grouped)
        assertTrue(
            whoCanSeeMeEmptyMessage(
                masterAdmin = false, onboardingCompleted = false,
                locationEnabled = false, screenTimeEnabled = false
            ).contains("have not completed sharing setup")
        )
        assertTrue(
            whoCanSeeMeEmptyMessage(
                masterAdmin = false, onboardingCompleted = true,
                locationEnabled = false, screenTimeEnabled = false
            ).contains("Master Admin chooses")
        )
    }

    @Test fun onboardingCopyStatesModuleVisibilityAndPermissionSkips() {
        val text = onboardingVisibilityText(masterAdmin = false)
        listOf(
            "tasks", "planner", "calendar", "focus", "habits",
            "Master Admin", "grants", "switches", "pause", "off later"
        ).forEach { assertTrue("missing $it", text.contains(it)) }
        assertTrue(
            onboardingPermissionConsequence("LOCATION", true, false)!!
                .contains("nothing can upload")
        )
        assertTrue(
            onboardingPermissionConsequence("SCREEN_TIME", true, false)!!
                .contains("Usage Access")
        )
        assertEquals(
            null, onboardingPermissionConsequence("LOCATION", false, false)
        )
        assertEquals(
            null, onboardingPermissionConsequence("LOCATION", true, true)
        )
    }

    @Test fun adminModerationVisibilityAndConfirmationCopy() {
        assertTrue(canAdminModerate(viewerIsMasterAdmin = true))
        assertFalse(canAdminModerate(viewerIsMasterAdmin = false))
        // Master Admin data is protected: never a delete subject, and a
        // member actor never moderates anyone.
        assertTrue(
            canAdminDeleteSubject(
                viewerIsMasterAdmin = true, subjectIsMasterAdmin = false
            )
        )
        assertFalse(
            canAdminDeleteSubject(
                viewerIsMasterAdmin = true, subjectIsMasterAdmin = true
            )
        )
        assertFalse(
            canAdminDeleteSubject(
                viewerIsMasterAdmin = false, subjectIsMasterAdmin = false
            )
        )
        // Every backend-supported category, canonical ids, in count order.
        assertEquals(
            listOf(
                "tasks", "planner", "accountability", "routines", "focus",
                "habits", "goals", "weekly-plans", "learning", "knowledge",
                "journal", "daily-reviews", "time-tracking", "distractions",
                "challenges", "study-notebooks", "notifications",
                "quick-capture", "location", "screen-time", "attachments",
                "achievements", "activity-history"
            ),
            adminDataCategories
        )
        // Calendar is derived; entries delete via the owning category.
        assertFalse(adminDataCategories.contains("calendar"))
        assertEquals("TASKS", adminDeleteCategoryForCalendarEntry("TASK"))
        assertEquals("PLANNER", adminDeleteCategoryForCalendarEntry("PLANNER"))
        assertEquals(null, adminDeleteCategoryForCalendarEntry("OTHER"))
        // Readable labels for canonical ids and People's uppercase aliases.
        assertEquals("Weekly plans", adminDataCategoryLabel("weekly-plans"))
        assertEquals("Screen time", adminDataCategoryLabel("screen-time"))
        assertEquals("Screen time", adminDataCategoryLabel("SCREEN_TIME"))
        assertEquals("Location history", adminDataCategoryLabel("location"))
        assertEquals("Study notebooks", adminDataCategoryLabel("study-notebooks"))
        assertEquals("Activity history", adminDataCategoryLabel("activity-history"))
        adminDataCategories.forEach { category ->
            assertTrue(
                "label for $category",
                adminDataCategoryLabel(category).isNotBlank() &&
                    adminDataCategoryLabel(category) != category
            )
        }
        // Member data confirmation states the exact server count.
        val exact = adminDeleteConfirmationText(
            "Member", "weekly-plans", null, 7L, exactCount = true
        )
        assertTrue(exact.contains("Member"))
        assertTrue(exact.contains("weekly plans"))
        assertTrue(exact.contains("exactly 7 item(s)"))
        assertTrue(exact.contains("cannot be undone"))
        // People confirmation keeps the honest visible-count wording.
        val clear = adminDeleteConfirmationText("Member", "LOCATION", null, 1L)
        assertTrue(clear.contains("location history"))
        assertTrue(clear.contains("At least 1 item(s)"))
        val item = adminDeleteConfirmationText(
            "Member", "TASKS", "Buy milk", null
        )
        assertTrue(item.contains("Buy milk"))
        assertTrue(
            adminDeleteSuccessText("Member", "tasks", null, 3L)
                .contains("Deleted 3")
        )
    }
}
