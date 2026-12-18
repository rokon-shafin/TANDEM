import com.tandem.study.StudyTopic;
import com.tandem.study.StudyPageRevision;
import com.tandem.study.persistence.*;
import jakarta.persistence.EntityManager;
import org.hibernate.cfg.Configuration;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.sql.DriverManager;
import java.time.*;
import java.util.UUID;
import java.util.function.Supplier;

class StudyPersistenceProbe {
    static EntityManager em;
    static <T> T transaction(Supplier<T> action) {
        var tx = em.getTransaction();
        tx.begin();
        try {
            T result = action.get();
            tx.commit();
            return result;
        } catch (RuntimeException | Error failure) {
            if (tx.isActive()) tx.rollback();
            throw failure;
        } finally {
            em.clear();
        }
    }
    static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
    public static void main(String[] args) throws Exception {
        String url = "jdbc:postgresql://127.0.0.1:" + args[0] + "/recovery_study";
        String user = System.getProperty("user.name");
        try (var c = DriverManager.getConnection(url, user, ""); var s = c.createStatement()) {
            s.executeUpdate("insert into users(email,display_name,password_hash,role) values " +
                    "('study-fixture@example.test','Study fixture','fixture-only','USER')");
        }
        long owner;
        try (var c = DriverManager.getConnection(url, user, ""); var s = c.createStatement();
             var r = s.executeQuery("select id from users where email='study-fixture@example.test'")) {
            r.next();
            owner = r.getLong(1);
        }
        var config = new Configuration().addAnnotatedClass(NotebookRow.class).addAnnotatedClass(PageRow.class)
                .addAnnotatedClass(TopicRow.class).addAnnotatedClass(CompletionRow.class)
                .setProperty("hibernate.connection.url", url).setProperty("hibernate.connection.username", user)
                .setProperty("hibernate.connection.password", "").setProperty("hibernate.hbm2ddl.auto", "validate");
        try (var factory = config.buildSessionFactory()) {
            em = factory.createEntityManager();
            try {
                var repos = new JpaRepositoryFactory(em);
                var service = new StudyNotebookService(repos.getRepository(NotebookRepository.class),
                        repos.getRepository(PageRepository.class), repos.getRepository(TopicRepository.class),
                        repos.getRepository(CompletionRepository.class), em,
                        Clock.fixed(Instant.parse("2026-12-18T12:34:56Z"), ZoneOffset.UTC));
                var notebook = transaction(() -> service.createNotebook(owner, "Biology")).notebook();
                transaction(() -> service.renameNotebook(notebook.id(), "Biology notes"));
                check(transaction(() -> service.notebooks(owner)).get(0).notebook().title().equals("Biology notes"),
                        "notebook rename");
                var date = LocalDate.of(2026, 12, 18);
                var page = transaction(() -> service.createPage(notebook.id(), date, ZoneId.of("Asia/Dhaka")))
                        .revision().page();
                try {
                    transaction(() -> service.createPage(notebook.id(), date, ZoneId.of("Asia/Dhaka")));
                    throw new AssertionError("duplicate dated page accepted");
                } catch (IllegalArgumentException expected) { }
                var added = transaction(() -> service.addTopic(page.id(), 0, "Cells", "Read chapter"));
                UUID topic = added.revision().page().topics().get(0).id();
                UUID operation = UUID.randomUUID();
                var finished = transaction(() -> service.transition(page.id(), 1, topic, operation,
                        StudyTopic.Action.COMPLETE, owner));
                check(finished.revision().version() == 2, "completion revision");
                var completedCard = transaction(() -> service.plannerCards(owner, date)).get(0);
                check(completedCard.summary().percent() == 100 && completedCard.topics().get(0).completed(),
                        "completed planner progress");
                var firstEvent = transaction(() -> service.history(topic)).get(0);
                check(firstEvent.event().at().equals(Instant.parse("2026-12-18T12:34:56Z")),
                        "completion timestamp");
                var retry = transaction(() -> service.transition(page.id(), 1, topic, operation,
                        StudyTopic.Action.COMPLETE, owner));
                check(retry.revision().version() == 2, "retry must not duplicate");
                try {
                    transaction(() -> service.editTopic(page.id(), 1, topic, "Changed", null));
                    throw new AssertionError("stale revision accepted");
                } catch (StudyPageRevision.RevisionConflict expected) { }
                transaction(() -> service.transition(page.id(), 2, topic, UUID.randomUUID(),
                        StudyTopic.Action.REOPEN, owner));
                var history = transaction(() -> service.history(topic));
                check(history.size() == 2 && history.get(0).event().action() == StudyTopic.Action.COMPLETE
                        && history.get(1).event().action() == StudyTopic.Action.REOPEN, "history retained");
                check(history.get(1).event().at().equals(Instant.parse("2026-12-18T12:34:56Z")),
                        "reopen timestamp");
                check(transaction(() -> service.plannerSummaries(java.util.List.of(notebook.id()), date))
                        .get(0).completed() == 0, "planner progress");
                var card = transaction(() -> service.plannerCards(owner, date)).get(0);
                check(card.topics().size() == 1 && !card.topics().get(0).completed(), "planner topic state");
                var details = transaction(() -> service.pagesForNotebooks(java.util.List.of(notebook.id())));
                check(details.get(notebook.id()).get(0).summary().remaining() == 1, "detail progress");
                check(transaction(() -> service.plannerCards(owner, date.plusDays(1))).isEmpty(), "planner date");
                transaction(() -> service.archiveTopic(page.id(), 3, topic));
                check(transaction(() -> service.page(page.id())).revision().page().activeCount() == 0,
                        "archived topic excluded");
                var extra = transaction(() -> service.addTopic(page.id(), 4, "Review", null));
                UUID second = extra.revision().page().topics().get(1).id();
                transaction(() -> service.moveTopic(page.id(), 5, second, 0));
                var edited = transaction(() -> service.editTopic(page.id(), 6, second, "Review cells", "Notes"));
                check(edited.revision().page().topics().get(0).id().equals(second), "topic order");
                check(transaction(() -> service.page(page.id())).revision().page().topics().get(0)
                        .title().equals("Review cells"), "topic edit persisted");
                transaction(() -> { service.archivePage(page.id(), 7); return null; });
                check(transaction(() -> service.page(page.id())).archivedAt() != null, "page archived");
                transaction(() -> { service.archiveNotebook(notebook.id()); return null; });
                check(transaction(() -> service.plannerSummaries(java.util.List.of(notebook.id()), date))
                        .isEmpty(), "archived notebook excluded from planner");
                transaction(() -> service.restoreNotebook(notebook.id()));
                var restored = transaction(() -> service.restorePage(page.id(), 8));
                check(restored.archivedAt() == null && restored.revision().version() == 9, "page restored");
                check(transaction(() -> service.history(topic)).size() == 2, "history preserved after restore");
                check(transaction(() -> service.plannerSummaries(java.util.List.of(notebook.id()), date))
                        .get(0).remaining() == 1, "restored planner progress");
                System.out.println("STUDY_PERSISTENCE_PASS");
            } finally {
                em.close();
            }
        }
    }
}
