import com.tandem.repository.FocusSessionRepository;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.springframework.data.domain.PageRequest;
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
                if (repo.lockStaleBefore(Instant.parse("2026-12-02T00:00:00Z"), PageRequest.of(0, 10))
                        .stream().noneMatch(s -> s.getId() == id))
                    throw new AssertionError("Missing stale session");
                tx.commit();
            } catch (RuntimeException | Error failure) {
                if (tx.isActive()) tx.rollback();
                throw failure;
            }
        }
        System.out.println("FOCUS_LOCK_QUERIES_PASS");
    }
}
