package com.tandem.service;

import com.tandem.model.*;
import com.tandem.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DemoDataSeederTest {
    private final Environment environment = mock(Environment.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final GoalRepository goals = mock(GoalRepository.class);
    private final HabitRepository habits = mock(HabitRepository.class);
    private final JournalEntryRepository journal = mock(JournalEntryRepository.class);
    private final ChallengeRepository challenges = mock(ChallengeRepository.class);
    private final ScheduledActivityRepository schedule = mock(ScheduledActivityRepository.class);
    private final FocusSessionRepository focus = mock(FocusSessionRepository.class);
    private final ClassRoutineRepository routines = mock(ClassRoutineRepository.class);

    private DemoDataSeeder seeder() {
        return new DemoDataSeeder(environment, passwords, users, tasks, goals, habits, journal, challenges, schedule, focus, routines);
    }

    @Test
    void seedsTwoRolesAndAllRequestedDemoModules() throws Exception {
        when(environment.getProperty("TANDEM_DEMO_PASSWORD", "")).thenReturn("demo-password-2026");
        when(passwords.encode("demo-password-2026")).thenReturn("encoded-demo-password");
        when(users.save(any(UserAccount.class))).thenAnswer(call -> call.getArgument(0));
        ApplicationArguments args = mock(ApplicationArguments.class);

        seeder().run(args);

        var accounts = org.mockito.ArgumentCaptor.forClass(UserAccount.class);
        verify(users, times(2)).save(accounts.capture());
        assertEquals(2, accounts.getAllValues().size());
        assertTrue(accounts.getAllValues().stream().anyMatch(u -> u.getRole() == UserAccount.Role.MASTER_ADMIN));
        assertTrue(accounts.getAllValues().stream().anyMatch(u -> u.getRole() == UserAccount.Role.USER));
        verify(tasks, times(4)).save(any(TaskRecord.class));
        verify(goals, times(2)).save(any(Goal.class));
        verify(habits, times(2)).save(any(Habit.class));
        verify(journal, times(2)).save(any(JournalEntry.class));
        verify(challenges).save(any(Challenge.class));
        verify(schedule, times(2)).save(any(ScheduledActivity.class));
        verify(focus, times(2)).save(any(FocusSession.class));
        verify(routines, times(2)).save(any(ClassRoutine.class));
    }

    @Test
    void doesNotOverwriteOrDuplicateReservedDemoAccounts() throws Exception {
        when(environment.getProperty("TANDEM_DEMO_PASSWORD", "")).thenReturn("demo-password-2026");
        when(users.existsByEmailIgnoreCase(DemoDataSeeder.ADMIN_EMAIL)).thenReturn(true);

        seeder().run(mock(ApplicationArguments.class));

        verify(users, never()).save(any(UserAccount.class));
        verifyNoInteractions(tasks, goals, habits, journal, challenges, schedule, focus, routines);
    }

    @Test
    void refusesToSeedWithoutAnExplicitDemoPassword() {
        when(environment.getProperty("TANDEM_DEMO_PASSWORD", "")).thenReturn("");
        assertThrows(IllegalStateException.class, () -> seeder().run(mock(ApplicationArguments.class)));
        verifyNoInteractions(users, tasks, goals, habits, journal, challenges, schedule, focus, routines);
    }
}
