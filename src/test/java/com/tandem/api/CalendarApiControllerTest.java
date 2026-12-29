package com.tandem.api;

import com.tandem.model.ClassRoutine;
import com.tandem.model.Goal;
import com.tandem.model.ScheduledActivity;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Calendar entries carry the owner's id so the phone can draw one stable dot
 * per member. Only entries already visible to the viewer reach summarise(),
 * so the id exposes nothing beyond the owner name already in the payload.
 */
class CalendarApiControllerTest {

    private static UserAccount user(long id, String name) {
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(id);
        when(user.getDisplayName()).thenReturn(name);
        return user;
    }

    @Test
    void entriesCarryOwnerIdAndMineSharedPartitionHolds() {
        UserAccount viewer = user(10L, "Rokon");
        UserAccount partner = user(11L, "Partner");

        TaskRecord ownTask = mock(TaskRecord.class);
        when(ownTask.getOwner()).thenReturn(viewer);
        when(ownTask.getId()).thenReturn(1L);
        when(ownTask.getTitle()).thenReturn("Mine");
        when(ownTask.getDeadlineTime()).thenReturn(LocalTime.of(9, 0));

        Goal partnerGoal = mock(Goal.class);
        when(partnerGoal.getOwner()).thenReturn(partner);
        when(partnerGoal.getId()).thenReturn(2L);
        when(partnerGoal.getTitle()).thenReturn("Theirs");
        when(partnerGoal.getProgress()).thenReturn(40);

        ScheduledActivity partnerActivity = mock(ScheduledActivity.class);
        when(partnerActivity.getOwner()).thenReturn(partner);
        when(partnerActivity.getId()).thenReturn(3L);
        when(partnerActivity.getTitle()).thenReturn("Run");
        when(partnerActivity.isAllDay()).thenReturn(false);
        when(partnerActivity.getStartTime()).thenReturn(LocalTime.of(6, 30));
        when(partnerActivity.getEndTime()).thenReturn(LocalTime.of(7, 0));

        ClassRoutine ownClass = mock(ClassRoutine.class);
        when(ownClass.getOwner()).thenReturn(viewer);
        when(ownClass.getId()).thenReturn(4L);
        when(ownClass.getSubject()).thenReturn("Operating Systems");
        when(ownClass.getStartTime()).thenReturn(LocalTime.of(10, 0));
        when(ownClass.getEndTime()).thenReturn(LocalTime.of(11, 0));

        List<TaskRecord> tasks = List.of(ownTask);
        List<Goal> goals = List.of(partnerGoal);
        List<ScheduledActivity> activities = List.of(partnerActivity);
        List<ClassRoutine> routines = List.of(ownClass);

        ApiDtos.CalendarDaySummary mine = CalendarApiController.summarise(
                tasks, goals, activities, routines, viewer.getId(), true);
        ApiDtos.CalendarDaySummary shared = CalendarApiController.summarise(
                tasks, goals, activities, routines, viewer.getId(), false);

        assertEquals(1, mine.tasks().size());
        assertEquals(10L, mine.tasks().get(0).ownerId());
        assertEquals("Rokon", mine.tasks().get(0).ownerName());
        assertEquals(1, mine.classes().size());
        assertEquals(10L, mine.classes().get(0).ownerId());
        assertTrue(mine.goals().isEmpty() && mine.activities().isEmpty());

        assertEquals(1, shared.goals().size());
        assertEquals(11L, shared.goals().get(0).ownerId());
        assertEquals(1, shared.activities().size());
        assertEquals(11L, shared.activities().get(0).ownerId());
        assertEquals("Partner", shared.activities().get(0).ownerName());
        assertTrue(shared.tasks().isEmpty() && shared.classes().isEmpty());
    }
}
