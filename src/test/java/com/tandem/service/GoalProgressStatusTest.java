package com.tandem.service;

import com.tandem.model.Goal;
import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoalProgressStatusTest {
    @Test
    void progressPreservesPausedStatusEvenAtOneHundred() {
        UserAccount owner = mock(UserAccount.class);
        when(owner.getId()).thenReturn(1L);
        when(owner.getRole()).thenReturn(UserAccount.Role.USER);
        Goal goal = new Goal();
        goal.setOwner(owner);
        goal.setStatus(Goal.Status.PAUSED);
        GoalRepository goals = mock(GoalRepository.class);
        when(goals.findWithOwnerById(2L)).thenReturn(Optional.of(goal));
        AchievementService achievements = mock(AchievementService.class);
        GoalProgressHistoryRepository history = mock(GoalProgressHistoryRepository.class);
        GoalService service = service(goals, history, achievements);

        service.updateProgress(2L, 100, owner);

        assertEquals(100, goal.getProgress());
        assertEquals(Goal.Status.PAUSED, goal.getStatus());
        verify(history).save(any());
        verify(achievements, never()).evaluate(any());
    }

    @Test
    void activeGoalCompletesAtOneHundredAndRejectsOutOfRangeProgress() {
        UserAccount owner = mock(UserAccount.class);
        when(owner.getId()).thenReturn(1L);
        when(owner.getRole()).thenReturn(UserAccount.Role.USER);
        Goal goal = new Goal();
        goal.setOwner(owner);
        GoalRepository goals = mock(GoalRepository.class);
        when(goals.findWithOwnerById(2L)).thenReturn(Optional.of(goal));
        AchievementService achievements = mock(AchievementService.class);
        GoalService service = service(goals, mock(GoalProgressHistoryRepository.class), achievements);

        assertThrows(IllegalArgumentException.class, () -> service.updateProgress(2L, 101, owner));
        service.updateProgress(2L, 100, owner);

        assertEquals(Goal.Status.COMPLETED, goal.getStatus());
        verify(achievements).evaluate(owner);
    }

    private GoalService service(GoalRepository goals, GoalProgressHistoryRepository history,
                                AchievementService achievements) {
        return new GoalService(goals, mock(ActivityRepository.class), history,
                mock(GoalMilestoneRepository.class), mock(NotificationService.class), achievements,
                mock(AuditLogRepository.class));
    }
}
