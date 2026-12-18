package com.tandem.service;

import com.tandem.model.*;
import com.tandem.repository.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.List;

/** Seeds a fresh, explicitly selected demo database. It never cleans or overwrites existing data. */
@Component
@Profile("demo")
public class DemoDataSeeder implements ApplicationRunner {
    public static final String ADMIN_EMAIL = "admin@tandem.demo";
    public static final String MEMBER_EMAIL = "member@tandem.demo";

    private final Environment environment;
    private final PasswordEncoder passwords;
    private final UserAccountRepository users;
    private final TaskRepository tasks;
    private final GoalRepository goals;
    private final HabitRepository habits;
    private final JournalEntryRepository journal;
    private final ChallengeRepository challenges;
    private final ScheduledActivityRepository schedule;
    private final FocusSessionRepository focusSessions;
    private final ClassRoutineRepository routines;

    public DemoDataSeeder(Environment environment, PasswordEncoder passwords, UserAccountRepository users,
                          TaskRepository tasks, GoalRepository goals, HabitRepository habits,
                          JournalEntryRepository journal, ChallengeRepository challenges,
                          ScheduledActivityRepository schedule, FocusSessionRepository focusSessions,
                          ClassRoutineRepository routines) {
        this.environment = environment;
        this.passwords = passwords;
        this.users = users;
        this.tasks = tasks;
        this.goals = goals;
        this.habits = habits;
        this.journal = journal;
        this.challenges = challenges;
        this.schedule = schedule;
        this.focusSessions = focusSessions;
        this.routines = routines;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String password = environment.getProperty("TANDEM_DEMO_PASSWORD", "");
        if (!com.tandem.security.PasswordPolicy.isValid(password)) {
            throw new IllegalStateException("Set TANDEM_DEMO_PASSWORD to 12 to 72 UTF-8 bytes to seed demo accounts.");
        }
        if (environment.acceptsProfiles(org.springframework.core.env.Profiles.of("prod"))) {
            throw new IllegalStateException("The demo profile must not run with the prod profile.");
        }
        if (users.existsByEmailIgnoreCase(ADMIN_EMAIL) || users.existsByEmailIgnoreCase(MEMBER_EMAIL)) {
            return; // Never overwrite accounts, clear data, or duplicate the seed.
        }

        UserAccount admin = account(ADMIN_EMAIL, "Alex Morgan", UserAccount.Role.MASTER_ADMIN, password, "LIGHT");
        UserAccount member = account(MEMBER_EMAIL, "Sam Rivera", UserAccount.Role.USER, password, "DARK");
        admin = users.save(admin);
        member = users.save(member);

        ZoneId zone = defaultZone();
        LocalDate today = LocalDate.now(zone);
        TaskRecord proposal = task(admin, "Polish the capstone proposal", "Check structure, references, and the final summary.",
                "University", TaskRecord.Priority.HIGH, today.plusDays(1), TaskRecord.Status.IN_PROGRESS, 75);
        TaskRecord securityReview = task(member, "Review Spring Security flows", "Check saved-request login and account lockout behavior.",
                "Programming", TaskRecord.Priority.CRITICAL, today, TaskRecord.Status.PENDING, 50);
        TaskRecord labReport = task(member, "Submit the database lab report", "Attach the final query plan and short findings.",
                "Study", TaskRecord.Priority.MEDIUM, today.minusDays(1), TaskRecord.Status.COMPLETED, 45);
        TaskRecord reading = task(admin, "Read the PostgreSQL indexing chapter", "Write down three examples to revisit.",
                "Reading", TaskRecord.Priority.LOW, today.plusDays(3), TaskRecord.Status.PENDING, 30);
        for (TaskRecord task : List.of(proposal, securityReview, labReport, reading)) tasks.save(task);

        Goal backendGoal = new Goal();
        backendGoal.setTitle("Ship the backend milestone");
        backendGoal.setDescription("Finish the API review, tests, and release notes.");
        backendGoal.setOwner(admin);
        backendGoal.setGoalType(Goal.GoalType.MONTHLY);
        backendGoal.setTargetDate(today.plusDays(12));
        backendGoal.setCategory("Project");
        backendGoal.setShared(true);
        backendGoal.setProgress(62);
        goals.save(backendGoal);

        Goal wellnessGoal = new Goal();
        wellnessGoal.setTitle("Build a steady study rhythm");
        wellnessGoal.setDescription("Protect focused study blocks on weekdays.");
        wellnessGoal.setOwner(member);
        wellnessGoal.setGoalType(Goal.GoalType.MONTHLY);
        wellnessGoal.setTargetDate(today.plusDays(20));
        wellnessGoal.setCategory("Personal");
        wellnessGoal.setProgress(35);
        goals.save(wellnessGoal);

        habits.save(new Habit(admin, "Morning reading", "Read before opening messages.", "Learning",
                Habit.Frequency.DAILY, null, 7, today.minusDays(14), LocalTime.of(7, 30)));
        habits.save(new Habit(member, "Walk after class", "A short walk to reset between study blocks.", "Health",
                Habit.Frequency.SELECTED_DAYS, "MONDAY,WEDNESDAY,FRIDAY", 3, today.minusDays(21), LocalTime.of(17, 0)));

        JournalEntry sharedReflection = new JournalEntry(admin, today, "A focused start", "I finished the outline and know the next small step.", JournalEntry.Mood.GOOD);
        sharedReflection.setHiddenFromMembers(false);
        journal.save(sharedReflection);
        journal.save(new JournalEntry(member, today.minusDays(1), "After the lab", "The join exercise was tricky, but the query plan makes sense now.", JournalEntry.Mood.GREAT));

        challenges.save(new Challenge(admin, "Focused study hours", "Work in short, distraction-free blocks.", 600, "minutes",
                today.with(DayOfWeek.MONDAY), today.with(DayOfWeek.MONDAY).plusDays(6)));

        schedule.save(new ScheduledActivity(admin, "Project review", "Review the proposal and list open questions.", today,
                LocalTime.of(10, 0), LocalTime.of(10, 45), false, "Project", TaskRecord.Priority.HIGH,
                "Bring the latest outline.", proposal, backendGoal, ScheduledActivity.Recurrence.NONE, null, null, 10));
        schedule.save(new ScheduledActivity(member, "Database systems lecture", "Room B-204", today,
                LocalTime.of(13, 30), LocalTime.of(15, 0), false, "Class", TaskRecord.Priority.MEDIUM,
                "Review joins before class.", securityReview, wellnessGoal, ScheduledActivity.Recurrence.NONE, null, null, 5));

        DayOfWeek weekday = today.getDayOfWeek();
        routines.save(new ClassRoutine(admin, weekday, LocalTime.of(9, 0), LocalTime.of(10, 15),
                "Software Architecture", "A-301", "Dr. Chen", ClassRoutine.Color.VIOLET));
        routines.save(new ClassRoutine(member, weekday, LocalTime.of(15, 30), LocalTime.of(16, 45),
                "Database Systems", "B-204", "Prof. Rahman", ClassRoutine.Color.BLUE));

        focusSessions.save(new FocusSession(admin, FocusSession.Type.FOCUS, 25 * 60, proposal, "Outline review"));
        focusSessions.save(new FocusSession(member, FocusSession.Type.FOCUS, 25 * 60, securityReview, "Security checklist"));
    }

    private UserAccount account(String email, String displayName, UserAccount.Role role, String rawPassword, String theme) {
        UserAccount user = new UserAccount();
        user.setEmail(email);
        user.setDisplayName(displayName);
        user.setRole(role);
        user.setPasswordHash(passwords.encode(rawPassword));
        user.setTimezone(defaultZone().getId());
        user.setTaskReminderMinutes(60);
        user.setAppearance(theme, "LAVENDER", "CLOUD", false, false);
        return user;
    }

    private ZoneId defaultZone() {
        String configured = environment.getProperty("app.time-zone");
        return ZoneId.of(configured == null || configured.isBlank() ? "Asia/Dhaka" : configured);
    }

    private TaskRecord task(UserAccount owner, String title, String description, String category,
                            TaskRecord.Priority priority, LocalDate deadline, TaskRecord.Status status, int estimate) {
        TaskRecord task = new TaskRecord();
        task.setTitle(title);
        task.setDescription(description);
        task.setOwner(owner);
        task.setCategory(category);
        task.setPriority(priority);
        task.setDeadline(deadline);
        task.setStatus(status);
        task.setEstimatedMinutes(estimate);
        return task;
    }
}
