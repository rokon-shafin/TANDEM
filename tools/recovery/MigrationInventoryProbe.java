import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;

/** Produces a catalog delta for each migration on a disposable local database. */
class MigrationInventoryProbe {
    record Snapshot(Map<String, String> tables, Map<String, String> columns,
                    Map<String, String> indexes, Map<String, String> constraints) {}

    static Map<String, String> query(Connection connection, String sql) throws Exception {
        var result = new TreeMap<String, String>();
        try (var statement = connection.createStatement(); var rows = statement.executeQuery(sql)) {
            while (rows.next()) result.put(rows.getString(1), rows.getString(2));
        }
        return result;
    }

    static Snapshot snapshot(String url, String user) throws Exception {
        try (var connection = DriverManager.getConnection(url, user, "")) {
            var tables = query(connection, """
                select table_name, table_type from information_schema.tables
                where table_schema='public' and table_name <> 'flyway_schema_history'
                """);
            var columns = query(connection, """
                select table_name || '.' || column_name,
                  concat_ws(' ', case
                    when character_maximum_length is not null then data_type || '(' || character_maximum_length || ')'
                    when data_type='numeric' then data_type || '(' || numeric_precision || ',' || numeric_scale || ')'
                    else data_type end, case when is_nullable='NO' then 'NOT NULL' end,
                    case when column_default is not null then 'DEFAULT ' || column_default end)
                from information_schema.columns
                where table_schema='public' and table_name <> 'flyway_schema_history'
                """);
            var indexes = query(connection, """
                select indexname, indexdef from pg_indexes
                where schemaname='public' and tablename <> 'flyway_schema_history'
                """);
            var constraints = query(connection, """
                select t.relname || '.' || c.conname, pg_get_constraintdef(c.oid)
                from pg_constraint c join pg_class t on t.oid=c.conrelid
                join pg_namespace n on n.oid=t.relnamespace
                where n.nspname='public' and t.relname <> 'flyway_schema_history'
                """);
            return new Snapshot(tables, columns, indexes, constraints);
        }
    }

    static void delta(String name, Map<String, String> before, Map<String, String> after) {
        var added = new TreeSet<>(after.keySet());
        added.removeAll(before.keySet());
        var removed = new TreeSet<>(before.keySet());
        removed.removeAll(after.keySet());
        var changed = new TreeSet<String>();
        for (var key : after.keySet())
            if (before.containsKey(key) && !Objects.equals(before.get(key), after.get(key))) changed.add(key);
        System.out.printf("### %s — %d added, %d changed, %d removed%n%n",
                name, added.size(), changed.size(), removed.size());
        for (var key : added) System.out.printf("- Added `%s` — `%s`%n", key, after.get(key));
        for (var key : changed) System.out.printf("- Changed `%s` — `%s`%n", key, after.get(key));
        for (var key : removed) System.out.printf("- Removed `%s`%n", key);
        System.out.println();
    }

    public static void main(String[] args) throws Exception {
        String base = "jdbc:postgresql://127.0.0.1:" + args[0] + "/";
        String user = System.getProperty("user.name");
        try (var connection = DriverManager.getConnection(base + "postgres", user, "");
             var statement = connection.createStatement()) {
            statement.execute("create database migration_inventory");
        }
        String url = base + "migration_inventory";
        var versions = new TreeMap<Integer, String>();
        try (var files = Files.list(Path.of("src/main/resources/db/migration"))) {
            files.filter(p -> p.getFileName().toString().matches("V[0-9]+__.*\\.sql"))
                .forEach(p -> versions.put(Integer.parseInt(p.getFileName().toString().split("__")[0].substring(1)),
                        p.getFileName().toString()));
        }
        if (versions.isEmpty()) throw new IllegalStateException("No versioned migrations found.");
        Snapshot previous = snapshot(url, user);
        System.out.println("# Disposable PostgreSQL migration inventory\n");
        for (var version : versions.entrySet()) {
            Flyway.configure().dataSource(url, user, "")
                    .locations("filesystem:src/main/resources/db/migration")
                    .target(version.getKey().toString()).load().migrate();
            Snapshot current = snapshot(url, user);
            System.out.printf("## %s%n%n", version.getValue());
            delta("Tables", previous.tables(), current.tables());
            delta("Columns", previous.columns(), current.columns());
            delta("Indexes", previous.indexes(), current.indexes());
            delta("Constraints", previous.constraints(), current.constraints());
            previous = current;
        }
        Flyway.configure().dataSource(url, user, "")
                .locations("filesystem:src/main/resources/db/migration").load().validate();
    }
}
