import com.tandem.repository.TaskRepository;
import com.tandem.repository.TimeEntryRepository;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.nio.file.*;
import java.sql.DriverManager;
import java.util.concurrent.*;

class TaskTimeCreditProbe {
    static long[] total(String url, String user, long id) throws Exception {
        try (var c = DriverManager.getConnection(url, user, "");
             var s = c.prepareStatement("select actual_minutes,actual_seconds_remainder from tasks where id=?")) {
            s.setLong(1, id);
            try (var r = s.executeQuery()) { r.next(); return new long[]{r.getLong(1), r.getLong(2)}; }
        }
    }

    public static void main(String[] args) throws Exception {
        String url = "jdbc:postgresql://127.0.0.1:" + args[0] + "/recovery_study";
        String user = System.getProperty("user.name");
        long owner = ReminderDeliveryProbe.userId(url, user);
        long id;
        try (var c = DriverManager.getConnection(url, user, "");
             var s = c.prepareStatement("""
                 insert into tasks(title,owner_id,category,priority,status)
                 values ('Time credit probe',?,'Study','MEDIUM','PENDING') returning id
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
        try (var factory = config.buildSessionFactory(); var workers = Executors.newFixedThreadPool(2)) {
            var gate = new CountDownLatch(1);
            Callable<Void> credit = () -> {
                try (var em = factory.createEntityManager()) {
                    var tx = em.getTransaction();
                    tx.begin();
                    try {
                        var repo = new JpaRepositoryFactory(em).getRepository(TaskRepository.class);
                        gate.await();
                        if (repo.creditElapsedSeconds(id, 35) != 1) throw new AssertionError("Credit failed");
                        tx.commit();
                    } catch (Exception | Error failure) {
                        if (tx.isActive()) tx.rollback();
                        throw failure;
                    }
                }
                return null;
            };
            var first = workers.submit(credit);
            var second = workers.submit(credit);
            gate.countDown();
            first.get(30, TimeUnit.SECONDS);
            second.get(30, TimeUnit.SECONDS);
            var result = total(url, user, id);
            if (result[0] != 1 || result[1] != 10) throw new AssertionError("Lost or rounded credit");
            try (var em = factory.createEntityManager()) {
                var tx = em.getTransaction(); tx.begin();
                try {
                    var repos = new JpaRepositoryFactory(em);
                    var tasks = repos.getRepository(TaskRepository.class);
                    if (tasks.creditElapsedSeconds(id, -1) != 0) throw new AssertionError("Negative credit");
                    tasks.creditElapsedSeconds(id, Long.MAX_VALUE);
                    var entries = repos.getRepository(TimeEntryRepository.class);
                    if (entries.lockTimerOwner(owner).isEmpty()) throw new AssertionError("Missing timer lock");
                    entries.findFirstByOwnerIdAndStoppedAtIsNullOrderByStartedAtDesc(owner);
                    tx.commit();
                } catch (RuntimeException | Error failure) {
                    if (tx.isActive()) tx.rollback();
                    throw failure;
                }
            }
            result = total(url, user, id);
            if (result[0] != 525600 || result[1] != 0) throw new AssertionError("Incorrect cap");
        }
        System.out.println("TASK_TIME_CREDIT_CONCURRENCY_PASS");
    }
}
