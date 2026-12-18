package com.tandem.controller;

import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import com.tandem.service.*;
import com.tandem.study.persistence.StudyNotebookService;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlannerFormErrorTest {
    @Test void conflictKeepsSubmittedFormAndDisplaysBusinessError() {
        var service = mock(ScheduleService.class);
        var users = mock(UserAccountRepository.class);
        var study = mock(StudyNotebookService.class);
        var user = new UserAccount();
        ReflectionTestUtils.setField(user, "id", 1L);
        user.setTimezone("UTC");
        var auth = mock(Authentication.class);
        when(auth.getName()).thenReturn("member@example.test");
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(user));
        var controller = new PlannerController(service, users, mock(TaskRepository.class), mock(GoalRepository.class),
                mock(ClassRoutineRepository.class), mock(MemberDataVisibilityService.class), study);
        var form = new PlannerController.ActivityForm(LocalDate.of(2026, 12, 18));
        form.setTitle("Study");
        var errors = new BeanPropertyBindingResult(form, "form");
        doThrow(new IllegalArgumentException("Schedule conflict on 2026-12-18."))
                .when(service).create(eq(user), eq("Study"), isNull(), eq(form.getActivityDate()),
                        isNull(), isNull(), eq(false), eq("Personal"), eq(com.tandem.model.TaskRecord.Priority.MEDIUM),
                        isNull(), isNull(), isNull(), eq(com.tandem.model.ScheduledActivity.Recurrence.NONE),
                        eq(""), isNull(), eq(-1));

        var model = new ExtendedModelMap();
        assertEquals("planner", controller.create(form, errors, auth, model));
        assertTrue(errors.hasGlobalErrors());
        assertEquals("Schedule conflict on 2026-12-18.", errors.getGlobalError().getDefaultMessage());
        assertEquals(form.getActivityDate(), model.get("date"));
    }

    @Test void editConflictRetainsSubmittedValuesAndReturnsToOriginalDay() {
        var service = mock(ScheduleService.class);
        var users = mock(UserAccountRepository.class);
        var user = new UserAccount();
        user.setTimezone("UTC");
        var auth = mock(Authentication.class);
        when(auth.getName()).thenReturn("member@example.test");
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(user));
        var controller = new PlannerController(service, users, mock(TaskRepository.class), mock(GoalRepository.class),
                mock(ClassRoutineRepository.class), mock(MemberDataVisibilityService.class), mock(StudyNotebookService.class));
        var form = new PlannerController.ActivityForm(LocalDate.of(2026, 12, 19));
        form.setTitle("Study");
        var errors = new BeanPropertyBindingResult(form, "activityForm");
        doThrow(new IllegalArgumentException("Time overlaps another activity.")).when(service)
                .update(eq(7L), eq(user), eq("Study"), isNull(), eq(form.getActivityDate()), isNull(), isNull(),
                        eq(false), eq("Personal"), eq(com.tandem.model.TaskRecord.Priority.MEDIUM), isNull(),
                        isNull(), isNull(), eq(com.tandem.model.ScheduledActivity.Recurrence.NONE),
                        eq(""), isNull(), eq(-1));
        var redirect = new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();
        var original = LocalDate.of(2026, 12, 18);

        assertEquals("redirect:/planner?date=2026-12-18", controller.edit(7L, form, errors, original, auth, redirect));
        assertSame(form, redirect.getFlashAttributes().get("plannerEditForm"));
        assertEquals(7L, redirect.getFlashAttributes().get("plannerEditId"));
        assertEquals(java.util.List.of("Time overlaps another activity."), redirect.getFlashAttributes().get("plannerEditError"));
    }

}
