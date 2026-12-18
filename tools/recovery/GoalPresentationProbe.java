import com.tandem.repository.*;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.nio.file.*;
import java.sql.DriverManager;
import java.util.*;

class GoalPresentationProbe {
    public static void main(String[] args) throws Exception {
        String url = "jdbc:postgresql://127.0.0.1:" + args[0] + "/recovery_study";
        String user = System.getProperty("user.name");
        long owner = ReminderDeliveryProbe.userId(url, user);
        List<Long> goals = new ArrayList<>();
        try (var c = DriverManager.getConnection(url, user, "")) {
            c.setAutoCommit(false);
            for (int i = 0; i < 3; i++) {
                try (var s = c.prepareStatement("insert into goals(title,owner_id,category,goal_type) values (?,?,'Study','CUSTOM') returning id")) {
                    s.setString(1, "Probe goal " + i);
                    s.setLong(2, owner);
                    try (var r = s.executeQuery()) { r.next(); goals.add(r.getLong(1)); }
                }
            }
            for (long goal : goals.subList(0, 2)) {
                try (var s = c.prepareStatement("""
                        insert into goal_progress_history(goal_id,actor_id,previous_progress,new_progress,created_at)
                        select ?,?,0,1,'2026-01-01T00:00:00Z'::timestamptz from generate_series(1,55)
                        """)) {
                    s.setLong(1, goal); s.setLong(2, owner); s.executeUpdate();
                }
                try (var s = c.prepareStatement("insert into goal_milestones(goal_id,title) values (?,'Milestone')")) {
                    s.setLong(1, goal); s.executeUpdate();
                }
            }
            c.commit();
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
            var histories = repos.getRepository(GoalProgressHistoryRepository.class);
            var milestones = repos.getRepository(GoalMilestoneRepository.class);
            var ids = histories.latestIdsByGoal(goals);
            if (ids.size() != 100) throw new AssertionError("Expected 50 histories per goal");
            var counts = new HashMap<Long, Integer>();
            for (var entry : histories.findAllByIdIn(ids)) {
                counts.merge(entry.getGoal().getId(), 1, Integer::sum);
                if (entry.getActor().getId() != owner) throw new AssertionError("Unexpected actor");
            }
            if (!counts.equals(Map.of(goals.get(0), 50, goals.get(1), 50)))
                throw new AssertionError("Unexpected history grouping");
            if (milestones.findAllByGoalIdInOrderByTargetDateAscIdAsc(goals).size() != 2)
                throw new AssertionError("Unexpected milestone count");
        }
        System.out.println("GOAL_PRESENTATION_BATCH_PASS");
    }
}
