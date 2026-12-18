package com.tandem.controller;

import com.tandem.model.Activity;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ReportActivityVisibilityTest {
    private final ReportController controller = new ReportController(mock(TaskRepository.class),
            mock(GoalRepository.class), mock(ActivityRepository.class), mock(ChallengeRepository.class),
            mock(UserAccountRepository.class));

    @Test
    void unrecognizedAndUnlinkedActivityRecordsAreHiddenFromMemberExports() {
        Activity unknown = new Activity(null, "changed", "FUTURE_MODULE", 42L);
        Activity unlinked = new Activity(null, "changed", null, null);

        assertFalse(controller.activityVisible(unknown, Set.of(), Set.of(), Set.of()));
        assertFalse(controller.activityVisible(unlinked, Set.of(), Set.of(), Set.of()));
    }

    @Test
    void knownActivityIsVisibleOnlyWhenItsUnderlyingRecordIsVisible() {
        Activity taskEvent = new Activity(null, "changed", "TASK", 5L);

        assertFalse(controller.activityVisible(taskEvent, Set.of(), Set.of(), Set.of()));
        assertTrue(controller.activityVisible(taskEvent, Set.of(5L), Set.of(), Set.of()));
    }
}
