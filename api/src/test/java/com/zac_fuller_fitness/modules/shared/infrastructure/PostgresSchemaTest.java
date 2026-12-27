package com.zac_fuller_fitness.modules.shared.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zac_fuller_fitness.api.config.AppConfig;
import com.zac_fuller_fitness.api.config.Secret;
import java.net.URI;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Runs the real migrations against a real Postgres (PT-E01-S05, S48). Uses Testcontainers, so it is
 * skipped when Docker is not running and a plain "gradlew test" still works; CI always has Docker.
 * To run it against an existing Postgres, set PT_TEST_PG_URL (a JDBC URL to an empty database, for
 * example jdbc:postgresql://127.0.0.1:5432/scratch) plus PT_TEST_PG_USER and PT_TEST_PG_PASSWORD.
 * The database is wiped first, so never point it at data you care about.
 */
class PostgresSchemaTest {

  private static final String TENANT_A = "00000000-0000-0000-0000-00000000000a";
  private static final String TENANT_B = "00000000-0000-0000-0000-00000000000b";
  private static final String MEMBER_A = "00000000-0000-0000-0000-0000000000a1";

  private static PostgreSQLContainer<?> container;
  private static String jdbcUrl;
  private static String user;
  private static String password;

  @BeforeAll
  static void migrate() throws SQLException {
    String externalUrl = System.getenv("PT_TEST_PG_URL");
    AppConfig.Postgres config;
    if (externalUrl != null) {
      jdbcUrl = externalUrl;
      user = System.getenv("PT_TEST_PG_USER");
      password = System.getenv("PT_TEST_PG_PASSWORD");
      URI uri = URI.create(externalUrl.substring("jdbc:".length()));
      config =
          new AppConfig.Postgres(
              uri.getHost(), uri.getPort(), uri.getPath().substring(1), user, new Secret(password));
      try (Connection c = connection();
          Statement s = c.createStatement()) {
        s.execute("DROP SCHEMA public CASCADE");
        s.execute("CREATE SCHEMA public");
      }
    } else {
      Assumptions.assumeTrue(
          DockerClientFactory.instance().isDockerAvailable(), "Docker is not running");
      container = new PostgreSQLContainer<>("postgres:17");
      container.start();
      jdbcUrl = container.getJdbcUrl();
      user = container.getUsername();
      password = container.getPassword();
      config =
          new AppConfig.Postgres(
              container.getHost(),
              container.getFirstMappedPort(),
              container.getDatabaseName(),
              user,
              new Secret(password));
    }
    assertEquals(2, Migrations.run(config));
    assertEquals(0, Migrations.run(config), "running again must be a no-op");
    try (Statement s = connection().createStatement()) {
      s.execute("INSERT INTO tenant (id, slug, display_name) VALUES ('" + TENANT_A + "','a','A')");
      s.execute("INSERT INTO tenant (id, slug, display_name) VALUES ('" + TENANT_B + "','b','B')");
      s.execute(
          "INSERT INTO account (id, email, password_hash)"
              + " VALUES ('00000000-0000-0000-0000-0000000000f1','Client@Example.com','x')");
      s.execute(
          "INSERT INTO tenant_membership (id, tenant_id, account_id, role, name) VALUES ('"
              + MEMBER_A
              + "','"
              + TENANT_A
              + "','00000000-0000-0000-0000-0000000000f1','CLIENT','Al')");
    }
  }

  private static List<String> names(ResultSet rows) throws SQLException {
    List<String> found = new ArrayList<>();
    while (rows.next()) {
      found.add(rows.getString(1));
    }
    return found;
  }

  @AfterAll
  static void stop() {
    if (container != null) {
      container.stop();
    }
  }

  private static Connection connection() throws SQLException {
    return DriverManager.getConnection(jdbcUrl, user, password);
  }

  private static void insertSession(String tenant, String start, String end, String status)
      throws SQLException {
    try (Statement s = connection().createStatement()) {
      s.execute(
          "INSERT INTO training_session (tenant_id, client_id, starts_at, ends_at, status) VALUES ('"
              + tenant
              + "','"
              + MEMBER_A
              + "','"
              + start
              + "','"
              + end
              + "','"
              + status
              + "')");
    }
  }

  @Test
  void twoActiveSessionsCannotOverlapInTheSameTrainerSlot() throws SQLException {
    insertSession(TENANT_A, "2026-12-01 09:00+00", "2026-12-01 10:00+00", "CONFIRMED");
    assertThrows(
        SQLException.class,
        () -> insertSession(TENANT_A, "2026-12-01 09:30+00", "2026-12-01 10:30+00", "PENDING"));
  }

  @Test
  void backToBackAndCancelledSessionsDoNotConflict() throws SQLException {
    insertSession(TENANT_A, "2026-12-02 09:00+00", "2026-12-02 10:00+00", "CONFIRMED");
    insertSession(TENANT_A, "2026-12-02 10:00+00", "2026-12-02 11:00+00", "CONFIRMED");
    insertSession(TENANT_A, "2026-12-02 09:00+00", "2026-12-02 10:00+00", "CANCELLED");
  }

  @Test
  void aSessionCannotPointAtAMembershipFromAnotherTenant() {
    assertThrows(
        SQLException.class,
        () -> insertSession(TENANT_B, "2026-12-03 09:00+00", "2026-12-03 10:00+00", "CONFIRMED"));
  }

  @Test
  void emailsAreUniqueIgnoringCase() {
    assertThrows(
        SQLException.class,
        () -> {
          try (Statement s = connection().createStatement()) {
            s.execute(
                "INSERT INTO account (email, password_hash) VALUES ('client@example.com','y')");
          }
        });
  }

  @Test
  void ledgerAmountsMustMatchTheirType() {
    assertThrows(
        SQLException.class,
        () -> {
          try (Statement s = connection().createStatement()) {
            s.execute(
                "INSERT INTO credit_ledger_entry (tenant_id, membership_id, type, amount_minor)"
                    + " VALUES ('"
                    + TENANT_A
                    + "','"
                    + MEMBER_A
                    + "','SPENT', 500)");
          }
        });
  }

  @Test
  void everyTenantOwnedTableHasANotNullTenantIdColumn() throws SQLException {
    String sql =
        "SELECT c.table_name FROM information_schema.tables c"
            + " WHERE c.table_schema = 'public' AND c.table_type = 'BASE TABLE'"
            + " AND c.table_name NOT IN ('tenant', 'account', 'flyway_schema_history')"
            + " AND NOT EXISTS (SELECT 1 FROM information_schema.columns k"
            + "   WHERE k.table_name = c.table_name AND k.table_schema = 'public'"
            + "   AND k.column_name = 'tenant_id' AND k.is_nullable = 'NO'"
            + "   AND k.data_type = 'uuid')";
    try (Statement s = connection().createStatement();
        ResultSet rows = s.executeQuery(sql)) {
      assertEquals(List.of(), names(rows), "tables without tenant_id UUID NOT NULL");
    }
  }

  @Test
  void timestampsAreTimestamptzAndMoneyIsMinorUnitsPlusCurrency() throws SQLException {
    String sql =
        "SELECT count(*) FROM information_schema.columns WHERE table_schema = 'public'"
            + " AND table_name <> 'flyway_schema_history'"
            + " AND data_type = 'timestamp without time zone'";
    try (Statement s = connection().createStatement();
        ResultSet rows = s.executeQuery(sql)) {
      assertTrue(rows.next());
      assertEquals(0, rows.getInt(1), "naive timestamps are not allowed; use timestamptz");
    }
  }

  @Test
  void everyMoneyColumnIsABigintOfMinorUnitsWithACurrencyColumnBesideIt() throws SQLException {
    String sql =
        "SELECT m.table_name, m.column_name FROM information_schema.columns m"
            + " WHERE m.table_schema = 'public' AND m.column_name LIKE '%amount_minor'"
            + " AND (m.data_type <> 'bigint' OR NOT EXISTS ("
            + "   SELECT 1 FROM information_schema.columns c"
            + "   WHERE c.table_schema = 'public' AND c.table_name = m.table_name"
            + "   AND c.column_name LIKE '%currency'))";
    try (Statement s = connection().createStatement();
        ResultSet rows = s.executeQuery(sql)) {
      assertEquals(List.of(), names(rows), "money columns without bigint or a currency column");
    }
  }

  @Test
  void aSessionsWorkoutsComeBackInOrderCanBeSwappedInOneTransactionAndGoWithTheSession()
      throws SQLException {
    String session = "00000000-0000-0000-0000-0000000005e1";
    String w1 = "00000000-0000-0000-0000-0000000000c1";
    String w2 = "00000000-0000-0000-0000-0000000000c2";
    String w3 = "00000000-0000-0000-0000-0000000000c3";
    try (Connection c = connection();
        Statement s = c.createStatement()) {
      s.execute(
          "INSERT INTO training_session (id, tenant_id, client_id, starts_at, ends_at, status)"
              + " VALUES ('"
              + session
              + "','"
              + TENANT_A
              + "','"
              + MEMBER_A
              + "','2027-01-01 09:00+00','2027-01-01 10:00+00','CONFIRMED')");
      // Inserted out of order on purpose: the position, not insertion order, decides.
      for (String[] row : new String[][] {{"3", w3}, {"1", w1}, {"2", w2}}) {
        s.execute(
            "INSERT INTO session_workout (session_id, position, tenant_id, workout_id) VALUES ('"
                + session
                + "',"
                + row[0]
                + ",'"
                + TENANT_A
                + "','"
                + row[1]
                + "')");
      }
      assertEquals(List.of(w1, w2, w3), workoutOrder(s, session));

      // Two workouts cannot share a slot.
      assertThrows(
          SQLException.class,
          () ->
              s.execute(
                  "INSERT INTO session_workout (session_id, position, tenant_id, workout_id)"
                      + " VALUES ('"
                      + session
                      + "',2,'"
                      + TENANT_A
                      + "','"
                      + w1
                      + "')"));

      // Swap positions 1 and 2 inside one transaction (the deferred key allows the clash).
      c.setAutoCommit(false);
      s.execute(
          "UPDATE session_workout SET position = 2 WHERE session_id = '"
              + session
              + "' AND workout_id = '"
              + w1
              + "'");
      s.execute(
          "UPDATE session_workout SET position = 1 WHERE session_id = '"
              + session
              + "' AND workout_id = '"
              + w2
              + "'");
      c.commit();
      c.setAutoCommit(true);
      assertEquals(List.of(w2, w1, w3), workoutOrder(s, session));

      s.execute("DELETE FROM training_session WHERE id = '" + session + "'");
      assertEquals(List.of(), workoutOrder(s, session));
    }
  }

  private static List<String> workoutOrder(Statement s, String session) throws SQLException {
    try (ResultSet rows =
        s.executeQuery(
            "SELECT workout_id FROM session_workout WHERE session_id = '"
                + session
                + "' ORDER BY position")) {
      return names(rows);
    }
  }
}
