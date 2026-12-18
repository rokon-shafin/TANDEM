import com.tandem.model.Goal;
import com.tandem.repository.*;
import com.tandem.service.GoalService;
import jakarta.persistence.Entity;
import org.hibernate.cfg.Configuration;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import java.nio.file.*;
import java.util.concurrent.*;

class GoalModeProbe {
    public static void main(String[] args) throws Exception {
        String url = "jdbc:postgresql://127.0.0.1:" + args[0] + "/recovery_study";
        String user = System.getProperty("user.name");
        long ownerId = ReminderDeliveryProbe.userId(url, user);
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
            var repos = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(factory));
            var owner = repos.getRepository(UserAccountRepository.class).findById(ownerId).orElseThrow();
            var goals = repos.getRepository(GoalRepository.class);
            var milestones = repos.getRepository(GoalMilestoneRepository.class);
            var history = repos.getRepository(GoalProgressHistoryRepository.class);
            var service = new GoalService(goals, repos.getRepository(ActivityRepository.class), history,
                    milestones, null, null, null);
            var proxy = new ProxyFactory(service);
            proxy.setProxyTargetClass(true);
            proxy.addAdvice(new TransactionInterceptor(new JpaTransactionManager(factory),
                    new AnnotationTransactionAttributeSource()));
            var goalsService = (GoalService) proxy.getProxy();
            var goal = goalsService.create("Mode probe", null, Goal.GoalType.CUSTOM, null, "Study", false,
                    owner, false, Goal.ProgressMode.MILESTONES);
            var first = goalsService.addMilestone(goal.getId(), "First", null, null, owner);
            goalsService.addMilestone(goal.getId(), "Second", null, null, owner);
            goalsService.completeMilestone(first.getId(), owner);
            goalsService.completeMilestone(first.getId(), owner);
            if (goals.findById(goal.getId()).orElseThrow().getProgress() != 50)
                throw new AssertionError("Expected half progress");
            goalsService.addMilestone(goal.getId(), "Third", null, null, owner);
            if (goals.findById(goal.getId()).orElseThrow().getProgress() != 33)
                throw new AssertionError("Expected recalculated progress");
            var ids = history.latestIdsByGoal(java.util.List.of(goal.getId()));
            if (ids.size() != 2) throw new AssertionError("Expected two progress changes");
            var concurrent = goalsService.create("Concurrent mode", null, Goal.GoalType.CUSTOM, null,
                    "Study", false, owner, false, Goal.ProgressMode.MILESTONES);
            var a = goalsService.addMilestone(concurrent.getId(), "A", null, null, owner);
            var b = goalsService.addMilestone(concurrent.getId(), "B", null, null, owner);
            goalsService.addMilestone(concurrent.getId(), "C", null, null, owner);
            try (var workers = Executors.newFixedThreadPool(2)) {
                var gate = new CountDownLatch(1);
                var firstDone = workers.submit(() -> { gate.await(); goalsService.completeMilestone(a.getId(), owner); return null; });
                var secondDone = workers.submit(() -> { gate.await(); goalsService.completeMilestone(b.getId(), owner); return null; });
                gate.countDown();
                firstDone.get(30, TimeUnit.SECONDS);
                secondDone.get(30, TimeUnit.SECONDS);
            }
            if (goals.findById(concurrent.getId()).orElseThrow().getProgress() != 66)
                throw new AssertionError("Concurrent milestone progress lost");
        }
        System.out.println("GOAL_MODE_LIFECYCLE_PASS");
    }
}
