package com.fitsphere.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Optional database bootstrap for hosted deployments (DB_AUTO_INIT=true).
 *
 * <p>Runs {@code schema.sql} (idempotent) and, only when the {@code users}
 * table is empty, {@code seed.sql}. The files are the ones in the repository's
 * {@code database/} folder; the backend never defines tables on its own.
 * Local development applies the same files with the mysql client instead.</p>
 */
public final class DatabaseInitializer {

    private static final Logger LOG = Logger.getLogger(DatabaseInitializer.class.getName());

    private DatabaseInitializer() {
    }

    public static void runIfEnabled() {
        if (!AppConfig.databaseAutoInit()) {
            return;
        }
        Path dir = Paths.get(AppConfig.databaseScriptsDir());
        Path schema = dir.resolve("schema.sql");
        Path seed = dir.resolve("seed.sql");
        if (!Files.isReadable(schema)) {
            LOG.warning("DB_AUTO_INIT is enabled but " + schema + " was not found. Skipping database setup.");
            return;
        }
        try (Connection connection = DatabaseConnection.getConnection()) {
            runScript(connection, schema);
            LOG.info("Database schema is up to date.");
            if (Files.isReadable(seed) && isEmpty(connection)) {
                connection.setAutoCommit(false);
                try {
                    runScript(connection, seed);
                    connection.commit();
                    LOG.info("Demo seed data loaded.");
                } catch (SQLException | IOException e) {
                    connection.rollback();
                    throw e;
                } finally {
                    connection.setAutoCommit(true);
                }
            }
        } catch (SQLException | IOException e) {
            LOG.log(Level.SEVERE, "Automatic database setup failed. Fix the cause and restart, "
                    + "or apply database/schema.sql and database/seed.sql manually.", e);
        }
    }

    private static boolean isEmpty(Connection connection) throws SQLException {
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
            return rs.next() && rs.getLong(1) == 0;
        }
    }

    private static void runScript(Connection connection, Path file) throws SQLException, IOException {
        String script = Files.readString(file, StandardCharsets.UTF_8);
        for (String statement : splitStatements(script)) {
            try (Statement st = connection.createStatement()) {
                st.execute(statement);
            }
        }
    }

    /**
     * Splits a SQL script into statements. Lines starting with "--" are
     * comments; a statement ends at a line whose last character is ";".
     */
    static List<String> splitStatements(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String rawLine : script.split("\\r?\\n")) {
            String line = rawLine.stripTrailing();
            if (line.strip().startsWith("--")) {
                continue;
            }
            if (line.isBlank() && current.length() == 0) {
                continue;
            }
            current.append(line).append('\n');
            if (line.endsWith(";")) {
                String statement = current.toString().strip();
                statement = statement.substring(0, statement.length() - 1).strip();
                if (!statement.isEmpty()) {
                    statements.add(statement);
                }
                current.setLength(0);
            }
        }
        String rest = current.toString().strip();
        if (!rest.isEmpty()) {
            statements.add(rest);
        }
        return statements;
    }
}
