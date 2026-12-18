import com.tandem.repository.NotificationRepository;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

import java.nio.file.*;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.concurrent.*;

class ReminderDeliveryProbe {
    static long userId(String url, String user) throws Exception {
        try (var c = DriverManager.getConnection(url, user, ""); var s = c.createStatement();
             var r = s.executeQuery("select id from users where email='study-fixture@example.test'")) {
            if (!r.next()) throw new IllegalStateException("Missing disposable fixture");
            return r.getLong(1);
        }
    }

    public static void main(String[] args) throws Exception {
        String url = "jdbc:postgresql://127.0.0.1:" + args[0] + "/recovery_study";
        String user = System.getProperty("user.name");
        long owner = userId(url, user);
        var config = new Configuration().setProperty("hibernate.connection.url", url)
                .setProperty("hibernate.connection.username", user).setProperty("hibernate.connection.password", "")
                .setProperty("hibernate.hbm2ddl.auto", "validate");
        try (var paths = Files.list(Path.of("target/classes/com/tandem/model"))) {
            for (var path : paths.filter(p -> p.toString().endsWith(".class") && !p.getFileName().toString().contains("$")).toList()) {
                var type = Class.forName("com.tandem.model." + path.getFileName().toString().replace(".class", ""));
                if (type.isAnnotationPresent(Entity.class)) config.addAnnotatedClass(type);
            }
        }
        try (var factory = config.buildSessionFactory(); var workers = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            Callable<Integer> insert = () -> {
                try (var em = factory.createEntityManager()) {
                    var tx = em.getTransaction();
                    tx.begin();
                    try {
                        var repo = new JpaRepositoryFactory(em).getRepository(NotificationRepository.class);
                        start.await();
                        int count = repo.insertReminderIfAbsent(owner, "Reminder", "Read", "/tasks",
                                "TASK_REMINDER", "probe-concurrent", Instant.parse("2026-12-18T08:00:00Z"));
                        tx.commit();
                        return count;
                    } catch (Exception failure) {
                        if (tx.isActive()) tx.rollback();
                        throw failure;
                    }
                }
            };
            var first = workers.submit(insert);
            var second = workers.submit(insert);
            start.countDown();
            if (first.get(30, TimeUnit.SECONDS) + second.get(30, TimeUnit.SECONDS) != 1) {
                throw new AssertionError("Concurrent reminder inserts did not deduplicate");
            }
        }
        System.out.println("REMINDER_CONCURRENT_INSERT_PASS");
    }
}
