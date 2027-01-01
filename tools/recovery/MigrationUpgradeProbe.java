import java.sql.*;
import java.util.List;
import org.flywaydb.core.Flyway;

/** Exercises the new migrations against seeded data on a synthetic V39 schema. */
class MigrationUpgradeProbe {
    private static String url(String port, String database) {
        return "jdbc:postgresql://127.0.0.1:" + port + "/" + database;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    public static void main(String[] args) throws Exception {
        String port = args[0];
        String user = System.getProperty("user.name");
        String database = "migration_upgrade_probe";
        try (Connection connection = DriverManager.getConnection(url(port, "postgres"), user, "");
             Statement statement = connection.createStatement()) {
            statement.execute("create database " + database);
        }

        String databaseUrl = url(port, database);
        Flyway.configure().dataSource(databaseUrl, user, "")
                .locations("filesystem:src/main/resources/db/migration")
                .target("39").load().migrate();

        long adminId;
        long memberId;
        try (Connection connection = DriverManager.getConnection(databaseUrl, user, "")) {
            try (PreparedStatement insert = connection.prepareStatement(
                    "insert into users(email, display_name, password_hash, role) values (?, ?, ?, ?) returning id")) {
                insert.setString(1, "admin@migration.test");
                insert.setString(2, "Admin");
                insert.setString(3, "unused-test-hash");
                insert.setString(4, "MASTER_ADMIN");
                try (ResultSet row = insert.executeQuery()) { row.next(); adminId = row.getLong(1); }
                insert.setString(1, "member@migration.test");
                insert.setString(2, "Member");
                insert.setString(3, "unused-test-hash");
                insert.setString(4, "USER");
                try (ResultSet row = insert.executeQuery()) { row.next(); memberId = row.getLong(1); }
            }
            try (PreparedStatement grant = connection.prepareStatement(
                    "insert into sharing_permission(viewer_id, subject_id, type, allowed) values (?, ?, ?, ?)")) {
                grant.setLong(1, memberId);
                grant.setLong(2, adminId);
                grant.setString(3, "TASKS");
                grant.setBoolean(4, true);
                grant.executeUpdate();
                grant.setString(3, "PLANNER");
                grant.setBoolean(4, false);
                grant.executeUpdate();
            }
            try (PreparedStatement session = connection.prepareStatement("""
                    insert into mobile_sessions(session_id, user_id, refresh_token_hash, token_secret, expires_at)
                    values (?, ?, ?, ?, now() + interval '30 days')
                    """)) {
                session.setString(1, "migration-upgrade-session");
                session.setLong(2, memberId);
                session.setString(3, "a".repeat(64));
                session.setString(4, "b".repeat(64));
                session.executeUpdate();
            }
        }

        Flyway.configure().dataSource(databaseUrl, user, "")
                .locations("filesystem:src/main/resources/db/migration").load().migrate();
        Flyway.configure().dataSource(databaseUrl, user, "")
                .locations("filesystem:src/main/resources/db/migration").load().validate();

        try (Connection connection = DriverManager.getConnection(databaseUrl, user, "")) {
            try (PreparedStatement query = connection.prepareStatement("""
                    select module, can_view, can_create, can_edit, can_delete
                    from member_data_visibility where owner_id = ? and viewer_id = ?
                    """)) {
                query.setLong(1, adminId);
                query.setLong(2, memberId);
                try (ResultSet rows = query.executeQuery()) {
                    int checked = 0;
                    while (rows.next()) {
                        String module = rows.getString("module");
                        boolean expectedView = module.equals("TASKS");
                        require(rows.getBoolean("can_view") == expectedView,
                                "V42 did not preserve explicit " + module + " visibility.");
                        require(!rows.getBoolean("can_create") && !rows.getBoolean("can_edit")
                                        && !rows.getBoolean("can_delete"),
                                "V41 unexpectedly widened CRUD rights for " + module + ".");
                        checked++;
                    }
                    require(checked == 2, "Expected both explicit TASKS and PLANNER decisions to be backfilled.");
                }
            }
            try (Statement statement = connection.createStatement();
                 ResultSet rows = statement.executeQuery("select access_expires_at <= now() from mobile_sessions")) {
                require(rows.next() && rows.getBoolean(1), "V40 did not expire the pre-existing access token.");
            }
            try (PreparedStatement module = connection.prepareStatement(
                    "insert into sharing_permission(viewer_id, subject_id, type, allowed) values (?, ?, ?, false)")) {
                for (String type : List.of("GOALS", "ROUTINE", "JOURNAL", "TIME_TRACKING", "LEARNING",
                        "KNOWLEDGE", "CHALLENGES", "WEEKLY_PLAN", "DAILY_REVIEW", "ACHIEVEMENTS")) {
                    module.setLong(1, memberId);
                    module.setLong(2, adminId);
                    module.setString(3, type);
                    module.addBatch();
                }
                int[] inserted = module.executeBatch();
                require(inserted.length == 10, "V43 did not accept every newly shared module type.");
            }
        }
        System.out.println("Synthetic V39 upgrade passed: V40 expiry, V41 read-only CRUD defaults, V42 explicit grant/revoke backfill, V43 module type constraint, and Flyway validation.");
    }
}
