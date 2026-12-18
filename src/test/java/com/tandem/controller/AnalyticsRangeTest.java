package com.tandem.controller;

import com.tandem.model.UserAccount;
import com.tandem.model.FocusSession;
import java.time.ZoneOffset;
import com.tandem.repository.*;
import com.tandem.service.HabitService;
import com.tandem.service.LearningPathService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnalyticsRangeTest {
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final GoalRepository goals = mock(GoalRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final FocusSessionRepository focus = mock(FocusSessionRepository.class);
    private final DistractionEntryRepository distractions = mock(DistractionEntryRepository.class);
    private final HabitService habits = mock(HabitService.class);
    private final LearningPathService learning = mock(LearningPathService.class);
    private final Authentication viewer = mock(Authentication.class);

    private AnalyticsController controller() {
        UserAccount account = new UserAccount();
        account.setTimezone("UTC");
        ReflectionTestUtils.setField(account, "id", 1L);
        when(viewer.getName()).thenReturn("member@example.test");
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(account));
        return new AnalyticsController(tasks, goals, users, focus, distractions, habits, learning);
    }

    @Test
    void invalidRangeShowsFallbackAndRetainsEnteredDates() {
        ExtendedModelMap model = new ExtendedModelMap();
        LocalDate from = LocalDate.of(2025, 4, 20);
        LocalDate to = from.minusDays(1);
        assertEquals("analytics", controller().analytics(viewer, "custom", from, to, model));
        assertNotNull(model.get("rangeError"));
        assertEquals(from, model.get("inputFrom"));
        assertEquals(to, model.get("inputTo"));
        assertEquals(7L, model.get("windowDays"));
    }

    @Test
    void malformedCustomDatesShowFallbackAndPreserveValidInput() {
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("analytics", controller().analyticsRequest(viewer, "custom", "2025-02-30", "2025-04-20", model));
        assertEquals(7L, model.get("windowDays"));
        assertEquals("", model.get("inputFrom"));
        assertEquals(LocalDate.of(2025, 4, 20), model.get("inputTo"));
        assertTrue(model.get("rangeError").toString().contains("valid dates"));
    }

    @Test
    void presetRangeIgnoresUnusedMalformedDates() {
        ExtendedModelMap model = new ExtendedModelMap();
        controller().analyticsRequest(viewer, "today", "invalid", "invalid", model);
        assertEquals(1L, model.get("windowDays"));
        assertNull(model.get("rangeError"));
    }

    @Test
    void thirtyOneDayRangeUsesDailyBuckets() {
        ExtendedModelMap model = new ExtendedModelMap();
        LocalDate from = LocalDate.of(2025, 4, 1);
        controller().analytics(viewer, "custom", from, from.plusDays(30), model);
        assertNull(model.get("rangeError"));
        assertEquals(1, model.get("bucketDays"));
        assertEquals(31, ((java.util.List<?>) model.get("trend")).size());
        verify(focus).findAllByOwnerIdAndStartedAtGreaterThanEqualAndStartedAtLessThanAndCompletedAtIsNotNullAndType(
                1L, from.atStartOfDay().toInstant(ZoneOffset.UTC),
                from.plusDays(31).atStartOfDay().toInstant(ZoneOffset.UTC), FocusSession.Type.FOCUS);
    }
}
