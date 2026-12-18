import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;

class MigrationProbe {
    static String base;
    static Connection connect(String db) throws Exception {
        return DriverManager.getConnection(base + db, System.getProperty("user.name"), "");
    }
    static Flyway flyway(String db, String target) {
        var config = Flyway.configure().dataSource(base + db, System.getProperty("user.name"), "")
                .locations("filesystem:src/main/resources/db/migration");
        if (target != null) config.target(target);
        return config.load();
    }
    static List<String> schema(String db) throws Exception {
        List<String> rows = new ArrayList<>();
        try (var c = connect(db); var s = c.createStatement(); var r = s.executeQuery(
                "select table_name,column_name,data_type,is_nullable,coalesce(column_default,'') " +
                "from information_schema.columns where table_schema='public' " +
                "and table_name <> 'flyway_schema_history' order by table_name,ordinal_position")) {
            while (r.next()) rows.add(String.join("|", r.getString(1), r.getString(2), r.getString(3),
                    r.getString(4), r.getString(5)));
        }
        return rows;
    }
    public static void main(String[] args) throws Exception {
        base = "jdbc:postgresql://127.0.0.1:" + args[0] + "/";
        try (var c = connect("postgres"); var s = c.createStatement()) {
            s.execute("create database recovery_clean");
            s.execute("create database recovery_upgrade");
            s.execute("create database recovery_study");
        }
        var clean = flyway("recovery_clean", null);
        var cleanResult = clean.migrate();
        clean.validate();
        var baseline = flyway("recovery_upgrade", "12");
        var baselineResult = baseline.migrate();
        var upgrade = flyway("recovery_upgrade", null);
        var upgradeResult = upgrade.migrate();
        upgrade.validate();
        var studyBaseline = flyway("recovery_study", "20").migrate();
        var studyUpgrade = flyway("recovery_study", null);
        var studyResult = studyUpgrade.migrate();
        studyUpgrade.validate();
        var cleanSchema = schema("recovery_clean");
        var upgradeSchema = schema("recovery_upgrade");
        System.out.println("V20_BASELINE migrations=" + studyBaseline.migrationsExecuted);
        System.out.println("V20_UPGRADE migrations=" + studyResult.migrationsExecuted);
        System.out.println("CLEAN migrations=" + cleanResult.migrationsExecuted);
        System.out.println("BASELINE migrations=" + baselineResult.migrationsExecuted);
        System.out.println("UPGRADE migrations=" + upgradeResult.migrationsExecuted);
        System.out.println("COLUMN_INVENTORY_MATCH=" + cleanSchema.equals(upgradeSchema) + " columns=" + cleanSchema.size());
        if (!cleanSchema.equals(upgradeSchema)) throw new IllegalStateException("Column inventories differ");
    }
}
