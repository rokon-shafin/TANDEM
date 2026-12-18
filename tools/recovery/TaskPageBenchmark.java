import com.tandem.repository.TaskPriorityOrder;
import com.tandem.repository.TaskRepository;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.nio.file.*;
import java.sql.DriverManager;
import java.util.Arrays;

/** Synthetic, local-only measurement. Run against the disposable probe cluster. */
class TaskPageBenchmark {
    public static void main(String[] args) throws Exception {
        String url = "jdbc:postgresql://127.0.0.1:" + args[0] + "/recovery_study";
        String user = System.getProperty("user.name");
        long owner = ReminderDeliveryProbe.userId(url, user);
        try (var c = DriverManager.getConnection(url, user, "");
             var s = c.prepareStatement("""
                insert into tasks(title,owner_id,category,priority,status)
                select 'BenchmarkFixture ' || n, ?, 'Study',
                  (array['LOW','MEDIUM','HIGH','CRITICAL'])[1 + (n % 4)], 'PENDING'
                from generate_series(1,10000) n
                """)) {
            s.setLong(1, owner);
            if (s.executeUpdate() != 10000) throw new AssertionError("Fixture size");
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
        try (var factory = config.buildSessionFactory()) {
            long[] millis = new long[20];
            for (int i = -3; i < millis.length; i++) {
                try (var em = factory.createEntityManager()) {
                    var tasks = new JpaRepositoryFactory(em).getRepository(TaskRepository.class);
                    var sort = JpaSort.unsafe(Sort.Direction.DESC, TaskPriorityOrder.RANK).and(Sort.by("id"));
                    long start = System.nanoTime();
                    var page = tasks.findVisiblePageTo(owner, false, null, "", "BenchmarkFixture", PageRequest.of(0, 50, sort));
                    long elapsed = (System.nanoTime() - start) / 1_000_000;
                    if (page.getTotalElements() != 10000 || page.getContent().size() != 50)
                        throw new AssertionError("Unexpected page");
                    if (i >= 0) millis[i] = elapsed;
                }
            }
            Arrays.sort(millis);
            System.out.printf("TASK_PAGE_SYNTHETIC rows=10000 runs=20 p50_ms=%d p95_ms=%d max_ms=%d%n",
                    millis[9], millis[18], millis[19]);
        }
    }
}
