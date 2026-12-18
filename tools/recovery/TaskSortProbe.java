import com.tandem.repository.TaskRepository;
import com.tandem.repository.TaskPriorityOrder;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.nio.file.*;
import java.sql.DriverManager;
import java.util.*;

class TaskSortProbe {
    public static void main(String[] args) throws Exception {
        String url = "jdbc:postgresql://127.0.0.1:" + args[0] + "/recovery_study";
        String user = System.getProperty("user.name");
        long owner = ReminderDeliveryProbe.userId(url, user);
        try (var c = DriverManager.getConnection(url, user, "");
             var s = c.prepareStatement("""
                insert into tasks(title,owner_id,category,priority,status)
                values (?,?,'Study',?,'PENDING')
                """)) {
            for (String priority : List.of("LOW", "HIGH", "CRITICAL", "MEDIUM", "HIGH")) {
                s.setString(1, "PriorityFixture " + priority);
                s.setLong(2, owner);
                s.setString(3, priority);
                s.executeUpdate();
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
        String rank = TaskPriorityOrder.RANK;
        try (var factory = config.buildSessionFactory(); var em = factory.createEntityManager()) {
            var tasks = new JpaRepositoryFactory(em).getRepository(TaskRepository.class);
            for (var direction : Sort.Direction.values()) {
                var sort = JpaSort.unsafe(direction, rank).and(Sort.by("id").ascending());
                List<String> actual = new ArrayList<>();
                List<Long> ids = new ArrayList<>();
                for (int page = 0; page < 3; page++) {
                    var result = tasks.findVisiblePageTo(owner, false, null, "", "PriorityFixture",
                            PageRequest.of(page, 2, sort));
                    result.forEach(t -> { actual.add(t.getPriority().name()); ids.add(t.getId()); });
                }
                var expected = direction == Sort.Direction.ASC
                        ? List.of("LOW","MEDIUM","HIGH","HIGH","CRITICAL")
                        : List.of("CRITICAL","HIGH","HIGH","MEDIUM","LOW");
                if (!actual.equals(expected)) throw new AssertionError("Unexpected order: " + actual);
                for (int i = 1; i < actual.size(); i++)
                    if (actual.get(i).equals(actual.get(i - 1)) && ids.get(i) <= ids.get(i - 1))
                        throw new AssertionError("Unstable tie ordering");
            }
        }
        System.out.println("TASK_PRIORITY_PAGING_PASS");
    }
}
