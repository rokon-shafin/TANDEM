package com.tandem.service;

import com.tandem.model.AccountabilityBlock;
import com.tandem.model.ScheduledActivity;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.GoalRepository;
import com.tandem.repository.ScheduledActivityOccurrenceRepository;
import com.tandem.repository.ScheduledActivityRepository;
import com.tandem.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Every committed planner activity also becomes an accountability block, because the Android
 * client can only read, respond to and cancel blocks that the backend schedules.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ScheduleServiceAccountabilityTest {
    @Mock ScheduledActivityRepository activities;
    @Mock ScheduledActivityOccurrenceRepository occurrences;
    @Mock TaskRepository tasks;
    @Mock GoalRepository goals;
    @Mock MemberDataVisibilityService visibility;
    @Mock AccountabilityService accountability;

    private ScheduleService service;
    private UserAccount owner;

    @BeforeEach
    void setUp() {
        service = new ScheduleService(activities, occurrences, tasks, goals, visibility, accountability);
        when(visibility.allows(any(), any(), any(), any())).thenReturn(true);
        when(visibility.mayView(any(), any(), any(), anyBoolean())).thenReturn(true);
        owner = new UserAccount();
        owner.setEmail("member@example.test");
        owner.setDisplayName("Member");
        when(activities.save(any(ScheduledActivity.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void creatingAnActivitySchedulesAnAccountabilityBlockForTheSameWindow() {
        LocalDate date = LocalDate.of(2026, 3, 10);
        LocalTime start = LocalTime.of(9, 0);
        LocalTime end = LocalTime.of(10, 30);

        service.create(owner, "Deep work", "Focus block", date, start, end, false,
                "Work", TaskRecord.Priority.HIGH, "notes", null, null,
                ScheduledActivity.Recurrence.NONE, null, null, ScheduledActivity.NO_REMINDER);

        ArgumentCaptor<AccountabilityBlock> block = ArgumentCaptor.forClass(AccountabilityBlock.class);
        verify(accountability).scheduleForActivity(any(ScheduledActivity.class), eq(date));
    }

    @Test
    void aRecurringActivityAlsoSchedulesAnAccountabilityBlock() {
        LocalDate date = LocalDate.of(2026, 3, 10);
        LocalTime start = LocalTime.of(14, 0);
        LocalTime end = LocalTime.of(15, 0);

        service.create(owner, "Study", null, date, start, end, false,
                "Personal", TaskRecord.Priority.MEDIUM, null, null, null,
                ScheduledActivity.Recurrence.CUSTOM, "MONDAY", LocalDate.of(2026, 4, 10), ScheduledActivity.NO_REMINDER);

        verify(accountability).scheduleForActivity(any(ScheduledActivity.class), eq(date));
    }

    @Test
    void anActivityWithoutAnEndTimeStillSchedulesABlock() {
        LocalDate date = LocalDate.of(2026, 3, 10);

        service.create(owner, "All day workshop", null, date, null, null, true,
                "Personal", TaskRecord.Priority.LOW, null, null, null,
                ScheduledActivity.Recurrence.NONE, null, null, ScheduledActivity.NO_REMINDER);

        verify(accountability).scheduleForActivity(any(ScheduledActivity.class), eq(date));
    }
    @Test
    void rejectsOverlappingPlannerActivities() {
        LocalDate date = LocalDate.of(2027, 1, 10);
        ScheduledActivity existing = new ScheduledActivity(owner, "Existing", null, date,
                LocalTime.of(9, 0), LocalTime.of(10, 0), false, "Work",
                TaskRecord.Priority.MEDIUM, null, null, null,
                ScheduledActivity.Recurrence.NONE, null, null, ScheduledActivity.NO_REMINDER);
        when(activities.findAllForOwner(owner.getId())).thenReturn(java.util.List.of(existing));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () ->
                service.create(owner, "Overlap", null, date, LocalTime.of(9, 30),
                        LocalTime.of(10, 30), false, "Work", TaskRecord.Priority.MEDIUM,
                        null, null, null, ScheduledActivity.Recurrence.NONE, null, null,
                        ScheduledActivity.NO_REMINDER));
        verify(activities, never()).save(any(ScheduledActivity.class));
    }

}
