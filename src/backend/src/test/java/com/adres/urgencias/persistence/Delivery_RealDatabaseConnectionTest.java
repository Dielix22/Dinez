package com.adres.urgencias.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Persistence and constraints against the REAL test database of the course server (not the
 * embedded PostgreSQL of ADR-0010).
 *
 * <p>The server address is not committed: set {@code DB_TEST_HOST} (env variable or
 * {@code -DDB_TEST_HOST=...}). Without it the tests are skipped, so the CI and the other
 * developers are not blocked. Optional: {@code DB_TEST_PORT} (5432), {@code DB_TEST_NAME},
 * {@code DB_TEST_USER}, {@code DB_TEST_PASSWORD}. The credentials below are those of a test
 * database and may stay in clear text.
 *
 * <p>Each test works on its own unique patient and removes it afterwards, so the shared database
 * is left as it was found.
 */
class Delivery_RealDatabaseConnectionTest {

    private static final String DEFAULT_DB = "g1-team-3-db-test";
    private static final String DEFAULT_USER = "g1_team_3_user_test";
    private static final String DEFAULT_PASSWORD = "g1_team_3_user_test";
    private static final String UNIQUE_VIOLATION = "23505";

    private static String url;
    private static String user;
    private static String password;

    private Connection connection;
    private String patientId;

    @BeforeAll
    static void connectAndPrepareSchema() throws SQLException {
        String host = setting("DB_TEST_HOST", null);
        assumeTrue(
                host != null && !host.isBlank(),
                "DB_TEST_HOST is not set: real database tests skipped");

        url =
                "jdbc:postgresql://%s:%s/%s"
                        .formatted(
                                host,
                                setting("DB_TEST_PORT", "5432"),
                                setting("DB_TEST_NAME", DEFAULT_DB));
        user = setting("DB_TEST_USER", DEFAULT_USER);
        password = setting("DB_TEST_PASSWORD", DEFAULT_PASSWORD);

        // Fails here with a clear message when the host, login or password is wrong.
        try (Connection probe = DriverManager.getConnection(url, user, password)) {
            assertTrue(probe.isValid(5), "Connection to the test database is not valid");
        }

        // Same Flyway settings as application.yaml: the real migrations build the real schema.
        Flyway.configure()
                .dataSource(url, user, password)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load()
                .migrate();
    }

    @BeforeEach
    void openConnection() throws SQLException {
        connection = DriverManager.getConnection(url, user, password);
        patientId = "TEST-" + UUID.randomUUID();
    }

    @AfterEach
    void removeTestDataAndClose() throws SQLException {
        if (connection == null) {
            return;
        }
        try (PreparedStatement delete =
                connection.prepareStatement("DELETE FROM patient WHERE patient_id = ?")) {
            delete.setString(1, patientId);
            delete.executeUpdate();
        } finally {
            connection.close();
        }
    }

    @Test
    void insertedPatientIsPersistedAndReadBack() throws SQLException {
        assertEquals(1, insertPatient(patientId, "Jorge", "Castaño"));

        // A second connection proves the row is committed, not only visible to the writer.
        try (Connection other = DriverManager.getConnection(url, user, password);
                PreparedStatement select =
                        other.prepareStatement(
                                "SELECT first_name, last_name, triage_level FROM patient"
                                        + " WHERE patient_id = ?")) {
            select.setString(1, patientId);
            try (ResultSet row = select.executeQuery()) {
                assertTrue(row.next(), "The inserted patient was not found");
                assertEquals("Jorge", row.getString("first_name"));
                assertEquals("Castaño", row.getString("last_name"));
                assertEquals(3, row.getInt("triage_level"));
            }
        }
    }

    @Test
    void secondInsertWithTheSamePrimaryKeyIsRejected() throws SQLException {
        insertPatient(patientId, "Jorge", "Castaño");

        SQLException error =
                assertThrows(SQLException.class, () -> insertPatient(patientId, "Otra", "Persona"));

        assertEquals(UNIQUE_VIOLATION, error.getSQLState());
        assertTrue(error.getMessage().contains("pk_patient"), error.getMessage());
        // The original row is untouched.
        assertEquals("Jorge", firstNameOf(patientId));
        assertEquals(1, countPatients(patientId));
    }

    private int insertPatient(String id, String firstName, String lastName) throws SQLException {
        try (PreparedStatement insert =
                connection.prepareStatement(
                        "INSERT INTO patient"
                                + " (patient_id, document, first_name, last_name, triage_level,"
                                + " created_at) VALUES (?, ?, ?, ?, 3, now())")) {
            insert.setString(1, id);
            insert.setString(2, "79456123");
            insert.setString(3, firstName);
            insert.setString(4, lastName);
            return insert.executeUpdate();
        }
    }

    private String firstNameOf(String id) throws SQLException {
        try (PreparedStatement select =
                connection.prepareStatement("SELECT first_name FROM patient WHERE patient_id = ?")) {
            select.setString(1, id);
            try (ResultSet row = select.executeQuery()) {
                assertTrue(row.next());
                return row.getString(1);
            }
        }
    }

    private int countPatients(String id) throws SQLException {
        try (PreparedStatement count =
                connection.prepareStatement("SELECT COUNT(*) FROM patient WHERE patient_id = ?")) {
            count.setString(1, id);
            try (ResultSet row = count.executeQuery()) {
                row.next();
                return row.getInt(1);
            }
        }
    }

    /** System property first, then environment variable, then the default. */
    private static String setting(String name, String defaultValue) {
        String value = System.getProperty(name, System.getenv(name));
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
