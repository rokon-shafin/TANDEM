package com.tandem.controller;

import com.tandem.model.UserAccount;
import com.tandem.repository.*;
import com.tandem.service.MemberDataVisibilityService;
import com.tandem.service.ScheduleService;
import com.tandem.study.StudyPageSummary;
import com.tandem.study.StudyPlannerCard;
import com.tandem.study.persistence.StudyNotebookService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlannerStudyPresentationTest {
    @Test
    void selectedDatePopulatesStudyCardsAndDateChangesReloadThem() {
        var schedule = mock(ScheduleService.class);
        var users = mock(UserAccountRepository.class);
        var study = mock(StudyNotebookService.class);
        var controller = new PlannerController(schedule, users, mock(TaskRepository.class),
                mock(GoalRepository.class), mock(ClassRoutineRepository.class),
                mock(MemberDataVisibilityService.class), study);
        var user = new UserAccount();
        ReflectionTestUtils.setField(user, "id", 1L);
        user.setTimezone("Asia/Dhaka");
        var principal = mock(Authentication.class);
        when(principal.getName()).thenReturn("member@example.test");
        when(users.findByEmailIgnoreCase("member@example.test")).thenReturn(Optional.of(user));
        var date = LocalDate.of(2026, 12, 18);
        var card = new StudyPlannerCard("Biology",
                new StudyPageSummary(UUID.randomUUID(), UUID.randomUUID(), date, 1, 2),
                List.of(new StudyPlannerCard.Topic(UUID.randomUUID(), "Cells", true),
                        new StudyPlannerCard.Topic(UUID.randomUUID(), "Review", false)));
        when(study.plannerCards(1L, date)).thenReturn(List.of(card));
        when(study.plannerCards(1L, date.plusDays(1))).thenReturn(List.of());

        var first = new ExtendedModelMap();
        assertEquals("planner", controller.page(date, "timeline", principal, first));
        assertEquals(List.of(card), first.get("studySummaries"));
        assertEquals(50, card.summary().percent());
        var next = new ExtendedModelMap();
        controller.page(date.plusDays(1), "timeline", principal, next);
        assertEquals(List.of(), next.get("studySummaries"));
    }
}
