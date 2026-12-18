package com.tandem.service;

import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class AchievementTimezoneTest {
    @Test
    void streakDaysAreCalculatedInTheAccountZoneAcrossDaylightSavingChange() {
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(12L);
        when(user.getTimezone()).thenReturn("America/New_York");
        TaskRecord first = completedAt("2026-03-08T04:30:00Z");
        TaskRecord second = completedAt("2026-03-09T04:30:00Z");
        TaskRepository tasks = mock(TaskRepository.class);
        when(tasks.findAllByOwnerIdAndCompletedAtIsNotNullAndDeletedAtIsNull(12L))
                .thenReturn(List.of(first, second));
        AchievementService service = new AchievementService(mock(AchievementRepository.class),
                mock(UserAchievementRepository.class), tasks, mock(GoalRepository.class),
                mock(NotificationService.class));
        Clock now = Clock.fixed(Instant.parse("2026-03-09T05:30:00Z"), ZoneOffset.UTC);

        AchievementService.Streak streak = service.streak(user, now);

        assertEquals(1, streak.current());
        assertEquals(1, streak.longest());
    }

    private TaskRecord completedAt(String instant) {
        TaskRecord task = mock(TaskRecord.class);
        when(task.getCompletedAt()).thenReturn(Instant.parse(instant));
        return task;
    }
}
