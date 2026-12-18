import java.nio.file.*;
import org.hibernate.cfg.Configuration;
import jakarta.persistence.Entity;

class HibernateSchemaProbe {
    public static void main(String[] args) throws Exception {
        for (String db : new String[]{"recovery_clean", "recovery_upgrade", "recovery_study"}) {
            Configuration config = new Configuration()
                .setProperty("hibernate.connection.url", "jdbc:postgresql://127.0.0.1:" + args[0] + "/" + db)
                .setProperty("hibernate.connection.username", System.getProperty("user.name"))
                .setProperty("hibernate.connection.password", "")
                .setProperty("hibernate.hbm2ddl.auto", "validate");
            for (String pkg : new String[]{"com.tandem.model", "com.tandem.study.persistence"}) {
                try (var paths = Files.list(Path.of("target/classes", pkg.replace('.', '/')))) {
                    for (Path path : paths.filter(p -> p.toString().endsWith(".class") && !p.getFileName().toString().contains("$")).toList()) {
                        Class<?> type = Class.forName(pkg + "." + path.getFileName().toString().replace(".class", ""));
                        if (type.isAnnotationPresent(Entity.class)) config.addAnnotatedClass(type);
                    }
                }
            }
            try (var factory = config.buildSessionFactory()) {
                System.out.println("HIBERNATE_VALIDATE_PASS " + db);
            }
        }
    }
}
