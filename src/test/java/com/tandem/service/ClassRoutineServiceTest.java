package com.tandem.service;

import com.tandem.model.ClassRoutine;
import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.ClassRoutineRepository;
import org.junit.jupiter.api.Test;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class ClassRoutineServiceTest {
    @Test
    void savesRoutineWithTheAuthenticatedOwnerAndSelectedTimes() {
        ClassRoutineRepository routines = mock(ClassRoutineRepository.class);
        AuditLogRepository audit = mock(AuditLogRepository.class);
        UserAccount owner = mock(UserAccount.class);
        when(owner.getId()).thenReturn(7L);
        when(routines.findAllByOwnerIdAndWeekday(7L, DayOfWeek.MONDAY)).thenReturn(List.of());
        when(routines.saveAndFlush(any(ClassRoutine.class))).thenAnswer(call -> call.getArgument(0));

        ClassRoutine saved = new ClassRoutineService(routines, audit).create(owner, DayOfWeek.MONDAY,
                LocalTime.of(8, 0), LocalTime.of(9, 30), "Algorithms", "B-204", "Professor",
                ClassRoutine.Color.BLUE);

        assertEquals(owner, saved.getOwner());
        assertEquals(LocalTime.of(8, 0), saved.getStartTime());
        assertEquals(LocalTime.of(9, 30), saved.getEndTime());
        verify(routines).saveAndFlush(any(ClassRoutine.class));
    }

    @Test
    void rejectsOverlappingClassForSameOwnerAndDay() {
        ClassRoutineRepository routines = mock(ClassRoutineRepository.class);
        AuditLogRepository audit = mock(AuditLogRepository.class);
        UserAccount owner = mock(UserAccount.class);
        ClassRoutine existing = mock(ClassRoutine.class);
        when(owner.getId()).thenReturn(7L);
        when(existing.getId()).thenReturn(3L);
        when(existing.getStartTime()).thenReturn(LocalTime.of(9, 0));
        when(existing.getEndTime()).thenReturn(LocalTime.of(10, 0));
        when(existing.getSubject()).thenReturn("Physics");
        when(routines.findAllByOwnerIdAndWeekday(7L, DayOfWeek.MONDAY)).thenReturn(List.of(existing));

        ClassRoutineService service = new ClassRoutineService(routines, audit);
        IllegalArgumentException conflict = assertThrows(IllegalArgumentException.class, () -> service.create(owner, DayOfWeek.MONDAY,
                LocalTime.of(9, 30), LocalTime.of(10, 30), "Calculus", null, null, ClassRoutine.Color.BLUE));
        assertTrue(conflict.getMessage().contains("Physics"));
        assertTrue(conflict.getMessage().contains("09:00 to 10:00"));
        verify(routines, never()).save(any());
    }
}
