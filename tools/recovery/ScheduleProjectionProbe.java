import com.tandem.model.ScheduledActivity;
import com.tandem.repository.*;
import com.tandem.service.ScheduleService;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.nio.file.*;
import java.sql.DriverManager;
import java.time.LocalDate;

class ScheduleProjectionProbe {
    public static void main(String[] args) throws Exception {
        String url = "jdbc:postgresql://127.0.0.1:" + args[0] + "/recovery_study";
        String user = System.getProperty("user.name");
        long owner = ReminderDeliveryProbe.userId(url, user);
        LocalDate day = LocalDate.of(2020, 1, 15);
        try (var c = DriverManager.getConnection(url, user, "")) {
            long activity;
            try (var s = c.prepareStatement("""
                insert into scheduled_activities(owner_id,title,activity_date,start_time,end_time)
                values (?,'Completed projection',?,'09:00','10:00') returning id
                """)) {
                s.setLong(1, owner); s.setObject(2, day);
                try (var r = s.executeQuery()) { r.next(); activity = r.getLong(1); }
            }
            try (var s = c.prepareStatement("""
                insert into scheduled_activity_occurrences(scheduled_activity_id,occurrence_date,status)
                values (?,?,'COMPLETED')
                """)) {
                s.setLong(1, activity); s.setObject(2, day); s.executeUpdate();
            }
        }
        var config = new Configuration().setProperty("hibernate.connection.url", url)
                .setProperty("hibernate.connection.username", user).setProperty("hibernate.connection.password", "")
                .setProperty("hibernate.hbm2ddl.auto", "validate");
        try (var paths = Files.list(Path.of("target/classes/com/tandem/model"))) {
            for (var path : paths.filter(p -> p.toString().endsWith(".class") && !p.getFileName().toString().contains("$")).toList()) {
                var type = Class.forName("com.tandem.model." + path.getFileName().toString().replace(".class", ""));
                if (type.isAnnotationPresent(Entity.class)) config.addAnnotatedClass(type);
            }
        }
        try (var factory = config.buildSessionFactory(); var em = factory.createEntityManager()) {
            var repos = new JpaRepositoryFactory(em);
            var ownerAccount = repos.getRepository(UserAccountRepository.class).findById(owner).orElseThrow();
            // The API v1 planner contract added an AccountabilityService collaborator to
            // ScheduleService. Only create() uses it, and this probe exercises day().
            var service = new ScheduleService(repos.getRepository(ScheduledActivityRepository.class),
                    repos.getRepository(ScheduledActivityOccurrenceRepository.class), null, null, null, null);
            var rows = service.day(ownerAccount, day);
            var row = rows.stream().filter(r -> r.activity().getTitle().equals("Completed projection")).findFirst().orElseThrow();
            if (row.status() != ScheduledActivity.Status.COMPLETED || row.overdue())
                throw new AssertionError("Completed occurrence projected incorrectly");
        }
        System.out.println("SCHEDULE_PROJECTION_PASS");
    }
}
