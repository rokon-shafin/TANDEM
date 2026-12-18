package com.tandem.service;

import com.tandem.model.*;
import com.tandem.repository.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoalMilestoneProgressTest {
    private final GoalRepository goals = mock(GoalRepository.class);
    private final GoalMilestoneRepository milestones = mock(GoalMilestoneRepository.class);
    private final GoalProgressHistoryRepository history = mock(GoalProgressHistoryRepository.class);
    private final AchievementService achievements = mock(AchievementService.class);
    private final UserAccount owner = new UserAccount();
    private final Goal goal = new Goal();

    private GoalService service() {
        ReflectionTestUtils.setField(owner, "id", 1L);
        ReflectionTestUtils.setField(goal, "id", 2L);
        goal.setOwner(owner);
        goal.setProgressMode(Goal.ProgressMode.MILESTONES);
        when(goals.lockForProgress(2L)).thenReturn(Optional.of(goal));
        return new GoalService(goals, mock(ActivityRepository.class), history, milestones,
                mock(NotificationService.class), achievements, mock(AuditLogRepository.class));
    }

    @Test void completingMilestonesUpdatesProgressAndRecordsHistoryOnce() {
        var service = service();
        var milestone = new GoalMilestone(goal, "Read", null, null);
        when(milestones.findGoalId(3L)).thenReturn(Optional.of(2L));
        when(milestones.findById(3L)).thenReturn(Optional.of(milestone));
        when(milestones.countByGoalId(2L)).thenReturn(2L);
        when(milestones.countByGoalIdAndCompletedTrue(2L)).thenReturn(1L);

        service.completeMilestone(3L, owner);
        service.completeMilestone(3L, owner);

        assertTrue(milestone.isCompleted());
        assertEquals(50, goal.getProgress());
        verify(history, times(1)).save(any(GoalProgressHistory.class));
        verify(achievements, never()).evaluate(any());
    }

    @Test void finalMilestoneCompletesGoalAndEvaluatesAchievements() {
        var service = service();
        var milestone = new GoalMilestone(goal, "Finish", null, null);
        goal.setProgress(50);
        when(milestones.findGoalId(3L)).thenReturn(Optional.of(2L));
        when(milestones.findById(3L)).thenReturn(Optional.of(milestone));
        when(milestones.countByGoalId(2L)).thenReturn(2L);
        when(milestones.countByGoalIdAndCompletedTrue(2L)).thenReturn(2L);

        service.completeMilestone(3L, owner);

        assertEquals(100, goal.getProgress());
        assertEquals(Goal.Status.COMPLETED, goal.getStatus());
        verify(achievements).evaluate(owner);
    }

    @Test void addingMilestoneRecalculatesProgressAndReopensCompletedGoal() {
        var service = service();
        goal.setProgress(100);
        goal.setStatus(Goal.Status.COMPLETED);
        when(milestones.countByGoalId(2L)).thenReturn(2L);
        when(milestones.countByGoalIdAndCompletedTrue(2L)).thenReturn(1L);

        service.addMilestone(2L, "Practice", null, null, owner);

        assertEquals(50, goal.getProgress());
        assertEquals(Goal.Status.ACTIVE, goal.getStatus());
        verify(history).save(any(GoalProgressHistory.class));
    }

    @Test void milestoneModeRejectsManualProgress() {
        var service = service();
        when(goals.findWithOwnerById(2L)).thenReturn(Optional.of(goal));
        assertThrows(IllegalArgumentException.class, () -> service.updateProgress(2L, 80, owner));
        verifyNoInteractions(history);
    }

    @Test void manualModeLeavesProgressUnchangedWhenMilestonesAreAdded() {
        var service = service();
        goal.setProgressMode(Goal.ProgressMode.MANUAL);
        goal.setProgress(25);

        service.addMilestone(2L, "Practice", null, null, owner);

        assertEquals(25, goal.getProgress());
        verify(milestones, never()).countByGoalId(anyLong());
        verifyNoInteractions(history);
    }
}
