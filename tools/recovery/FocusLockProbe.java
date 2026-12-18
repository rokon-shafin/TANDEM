import com.tandem.repository.FocusSessionRepository;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.nio.file.*;
import java.sql.DriverManager;
import java.time.Instant;

class FocusLockProbe {
    public static void main(String[] args) throws Exception {
        String url = "jdbc:postgresql://127.0.0.1:" + args[0] + "/recovery_study";
        String user = System.getProperty("user.name");
        long owner = ReminderDeliveryProbe.userId(url, user);
        long id;
        try (var c = DriverManager.getConnection(url, user, "");
             var s = c.prepareStatement("""
                 insert into focus_sessions(owner_id,session_type,planned_seconds,started_at)
                 values (?,'FOCUS',1500,'2026-12-01T08:00:00Z') returning id
                 """)) {
            s.setLong(1, owner);
            try (var r = s.executeQuery()) { r.next(); id = r.getLong(1); }
        }
        long timed, future, paused, stopwatch;
        try (var c = DriverManager.getConnection(url, user, "");
             var s = c.prepareStatement("""
                 insert into focus_sessions(owner_id,session_type,planned_seconds,started_at,paused_at)
                 values (?,?,?,?,?) returning id
                 """)) {
            String[][] fixtures = {
                {"FOCUS", "600", "2026-12-01T23:50:00Z", null},
                {"FOCUS", "1500", "2026-12-01T23:59:00Z", null},
                {"FOCUS", "600", "2026-12-01T23:50:00Z", "2026-12-01T23:55:00Z"},
                {"STOPWATCH", "0", "2026-12-01T20:00:00Z", null}
            };
            long[] ids = new long[4];
            for (int i = 0; i < fixtures.length; i++) {
                s.setLong(1, owner); s.setString(2, fixtures[i][0]); s.setInt(3, Integer.parseInt(fixtures[i][1]));
                s.setTimestamp(4, java.sql.Timestamp.from(Instant.parse(fixtures[i][2])));
                s.setTimestamp(5, fixtures[i][3] == null ? null : java.sql.Timestamp.from(Instant.parse(fixtures[i][3])));
                try (var r = s.executeQuery()) { r.next(); ids[i] = r.getLong(1); }
            }
            timed = ids[0]; future = ids[1]; paused = ids[2]; stopwatch = ids[3];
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
            var repo = new JpaRepositoryFactory(em).getRepository(FocusSessionRepository.class);
            var tx = em.getTransaction();
            tx.begin();
            try {
                if (repo.lockWithTaskById(id).isEmpty()) throw new AssertionError("Missing session");
                var due = repo.lockDue(Instant.parse("2026-12-02T00:00:00Z"),
                        Instant.parse("2026-12-01T00:00:00Z")).stream().map(s -> s.getId()).toList();
                if (!due.contains(id) || !due.contains(timed) || due.contains(future)
                        || due.contains(paused) || due.contains(stopwatch))
                    throw new AssertionError("Incorrect due session selection");
                tx.commit();
            } catch (RuntimeException | Error failure) {
                if (tx.isActive()) tx.rollback();
                throw failure;
            }
        }
        System.out.println("FOCUS_LOCK_QUERIES_PASS");
    }
}
