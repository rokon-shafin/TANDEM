import com.tandem.repository.NotificationRepository;
import com.tandem.repository.ReminderWatermarkRepository;
import com.tandem.service.*;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import java.nio.file.*;
import java.sql.DriverManager;
import java.time.*;
import java.util.concurrent.*;

class ReminderRecoveryProbe {
    static class Delivery extends NotificationService {
        final NotificationRepository notifications;
        final long owner;
        volatile boolean fail;
        Delivery(NotificationRepository notifications, long owner) {
            super(notifications, null, null, null, null, null, null, null, null, Clock.systemUTC());
            this.notifications = notifications;
            this.owner = owner;
        }
        @Override public void recover(ReminderKind kind, Instant from, Instant through) {
            notifications.insertReminderIfAbsent(owner, "Recovery probe", "Batch", "/tasks",
                    "TASK_REMINDER", "probe-batch:" + through, through);
            if (fail) throw new IllegalStateException("Injected failure");
        }
    }

    static Instant cursor(String url, String user) throws Exception {
        try (var c = DriverManager.getConnection(url, user, "");
             var s = c.createStatement();
             var r = s.executeQuery("select processed_through from reminder_watermarks where job_name='HABITS'")) {
            if (!r.next()) throw new AssertionError("Missing cursor");
            return r.getTimestamp(1).toInstant();
        }
    }

    static long count(String url, String user, Instant through) throws Exception {
        try (var c = DriverManager.getConnection(url, user, "");
             var s = c.prepareStatement("select count(*) from notifications where dedupe_key=?")) {
            s.setString(1, "probe-batch:" + through);
            try (var r = s.executeQuery()) { r.next(); return r.getLong(1); }
        }
    }

    public static void main(String[] args) throws Exception {
        String url = "jdbc:postgresql://127.0.0.1:" + args[0] + "/recovery_study";
        String user = System.getProperty("user.name");
        long owner = ReminderDeliveryProbe.userId(url, user);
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
            var em = SharedEntityManagerCreator.createSharedEntityManager(factory);
            var repos = new JpaRepositoryFactory(em);
            var watermarks = repos.getRepository(ReminderWatermarkRepository.class);
            var delivery = new Delivery(repos.getRepository(NotificationRepository.class), owner);
            var target = new ReminderRecoveryService(watermarks, delivery);
            var proxy = new ProxyFactory(target);
            proxy.setProxyTargetClass(true);
            proxy.addAdvice(new TransactionInterceptor(new JpaTransactionManager(factory),
                    new AnnotationTransactionAttributeSource()));
            var recovery = (ReminderRecoveryService) proxy.getProxy();
            Instant start = Instant.parse("2026-12-01T08:00:00Z");
            recovery.recoverBatch(ReminderKind.HABITS, start);
            Instant next = start.plusSeconds(86400);
            delivery.fail = true;
            try {
                recovery.recoverBatch(ReminderKind.HABITS, start.plusSeconds(3 * 86400));
                throw new AssertionError("Expected injected failure");
            } catch (IllegalStateException expected) {
                if (!expected.getMessage().equals("Injected failure")) throw expected;
            }
            if (!cursor(url, user).equals(start) || count(url, user, next) != 0)
                throw new AssertionError("Failed batch was not rolled back");
            delivery.fail = false;
            var gate = new CountDownLatch(1);
            Callable<Void> run = () -> {
                gate.await();
                while (recovery.recoverBatch(ReminderKind.HABITS, start.plusSeconds(3 * 86400))) {}
                return null;
            };
            var first = workers.submit(run);
            var second = workers.submit(run);
            gate.countDown();
            first.get(30, TimeUnit.SECONDS);
            second.get(30, TimeUnit.SECONDS);
            if (!cursor(url, user).equals(start.plusSeconds(3 * 86400)))
                throw new AssertionError("Cursor did not reach target");
            for (int day = 1; day <= 3; day++) {
                if (count(url, user, start.plusSeconds(day * 86400L)) != 1)
                    throw new AssertionError("Missing or duplicate batch " + day);
            }
        }
        System.out.println("REMINDER_RECOVERY_ROLLBACK_CONCURRENCY_PASS");
    }
}
