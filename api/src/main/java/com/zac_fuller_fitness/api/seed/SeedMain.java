package com.zac_fuller_fitness.api.seed;

import com.couchbase.client.java.Bucket;
import com.couchbase.client.java.Cluster;
import com.couchbase.client.java.Collection;
import com.couchbase.client.java.kv.ScanOptions;
import com.couchbase.client.java.kv.ScanType;
import com.zac_fuller_fitness.api.config.AppConfig;
import com.zac_fuller_fitness.api.config.SeedGuard;
import com.zac_fuller_fitness.modules.shared.infrastructure.Migrations;
import io.vertx.ext.auth.hashing.HashingStrategy;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.postgresql.ds.PGSimpleDataSource;

/**
 * Seeds local data (PT-E01-S03): the default tenant, the trainer account, sample plans and sample
 * exercises. Run with {@code ./gradlew :api:seed} (idempotent), or {@code -PseedReset=true} to wipe
 * the dev databases first and rebuild them from the migrations.
 *
 * <p>{@link SeedGuard} runs first and refuses unless SEED_ALLOWED=true, the hosts are local and the
 * Stripe key is not live, so this can never touch a hosted environment.
 */
public final class SeedMain {

  private static final String TRAINER_ID_SEED = "seed-trainer-account";

  private SeedMain() {}

  /** A sample exercise. Field names are provisional until the Couchbase data model story (S28). */
  record Exercise(String slug, String name, String muscleGroup, String equipment, String steps) {}

  static final List<Exercise> EXERCISES =
      List.of(
          new Exercise(
              "back-squat",
              "Back squat",
              "LEGS",
              "BARBELL",
              "Bar on upper back, sit down and back, drive up through the feet."),
          new Exercise(
              "deadlift",
              "Deadlift",
              "BACK",
              "BARBELL",
              "Hinge at the hips, flat back, push the floor away."),
          new Exercise(
              "bench-press",
              "Bench press",
              "CHEST",
              "BARBELL",
              "Shoulder blades back, lower to the chest, press up."),
          new Exercise(
              "overhead-press",
              "Overhead press",
              "SHOULDERS",
              "BARBELL",
              "Brace the core, press the bar overhead, lock out."),
          new Exercise(
              "pull-up",
              "Pull-up",
              "BACK",
              "BODYWEIGHT",
              "Hang from the bar, pull the chest to the bar."),
          new Exercise(
              "push-up",
              "Push-up",
              "CHEST",
              "BODYWEIGHT",
              "Straight line from head to heels, lower the chest, press up."),
          new Exercise(
              "lunge",
              "Walking lunge",
              "LEGS",
              "DUMBBELLS",
              "Step forward, back knee towards the floor, drive through the front heel."),
          new Exercise(
              "plank",
              "Plank",
              "CORE",
              "BODYWEIGHT",
              "Forearms down, body in a straight line, hold."),
          new Exercise(
              "kettlebell-swing",
              "Kettlebell swing",
              "FULL_BODY",
              "KETTLEBELL",
              "Hinge, snap the hips, let the bell float to chest height."),
          new Exercise(
              "rowing-intervals",
              "Rowing intervals",
              "CARDIO",
              "ROWER",
              "Legs, body, arms; recover in reverse. 30 seconds on, 30 off."));

  public static void main(String[] args) throws SQLException {
    boolean isReset = args.length > 0 && args[0].equals("--reset");
    AppConfig config = AppConfig.fromEnv();
    SeedGuard.assertSafe(config);

    String trainerEmail = System.getenv().getOrDefault("SEED_TRAINER_EMAIL", "trainer@pt.local");
    String trainerPassword = System.getenv("SEED_TRAINER_PASSWORD");
    if (trainerPassword == null || trainerPassword.length() < 8) {
      throw new IllegalStateException(
          "Set SEED_TRAINER_PASSWORD (at least 8 characters) to the password for the seeded trainer.");
    }

    PGSimpleDataSource dataSource = dataSource(config.postgres());
    if (isReset) {
      resetPostgres(dataSource);
    }
    Migrations.run(config.postgres());
    UUID tenantId = seedPostgres(dataSource, config, trainerEmail, trainerPassword);
    seedCouchbase(config.couchbase(), tenantId, isReset);
    System.out.println(
        "Seeded tenant '"
            + config.http().defaultTenantSlug()
            + "' ("
            + tenantId
            + "), trainer "
            + trainerEmail
            + ", 3 plans, "
            + EXERCISES.size()
            + " exercises.");
  }

  private static PGSimpleDataSource dataSource(AppConfig.Postgres postgres) {
    PGSimpleDataSource dataSource = new PGSimpleDataSource();
    dataSource.setServerNames(new String[] {postgres.host()});
    dataSource.setPortNumbers(new int[] {postgres.port()});
    dataSource.setDatabaseName(postgres.database());
    dataSource.setUser(postgres.user());
    dataSource.setPassword(postgres.password().value());
    return dataSource;
  }

  private static void resetPostgres(PGSimpleDataSource dataSource) throws SQLException {
    try (Connection c = dataSource.getConnection();
        Statement s = c.createStatement()) {
      s.execute("DROP SCHEMA public CASCADE");
      s.execute("CREATE SCHEMA public");
    }
    System.out.println("Postgres schema wiped.");
  }

  static UUID seedPostgres(
      PGSimpleDataSource dataSource, AppConfig config, String email, String password)
      throws SQLException {
    UUID accountId = UUID.nameUUIDFromBytes(TRAINER_ID_SEED.getBytes());
    try (Connection c = dataSource.getConnection()) {
      c.setAutoCommit(false);
      UUID tenantId;
      try (PreparedStatement ps =
          c.prepareStatement(
              "INSERT INTO tenant (slug, display_name) VALUES (?, ?)"
                  + " ON CONFLICT (slug) DO UPDATE SET display_name = EXCLUDED.display_name"
                  + " RETURNING id")) {
        ps.setString(1, config.http().defaultTenantSlug());
        ps.setString(2, "Zac Fuller Fitness");
        var rows = ps.executeQuery();
        rows.next();
        tenantId = rows.getObject(1, UUID.class);
      }
      try (PreparedStatement ps =
          c.prepareStatement(
              "INSERT INTO account (id, email, password_hash, is_email_verified)"
                  + " VALUES (?, ?, ?, TRUE) ON CONFLICT (id) DO NOTHING")) {
        ps.setObject(1, accountId);
        ps.setString(2, email);
        ps.setString(3, hash(password));
        ps.executeUpdate();
      }
      try (PreparedStatement ps =
          c.prepareStatement(
              "INSERT INTO tenant_membership (tenant_id, account_id, role, name)"
                  + " VALUES (?, ?, 'TRAINER', 'Zac') ON CONFLICT (tenant_id, account_id) DO NOTHING")) {
        ps.setObject(1, tenantId);
        ps.setObject(2, accountId);
        ps.executeUpdate();
      }
      String[][] plans = {
        {"Starter", "Four sessions a month to build the habit.", "12000", "4"},
        {"Standard", "Two sessions a week with a programme to follow.", "22000", "8"},
        {"Premium", "Three sessions a week plus check-ins and nutrition guidance.", "30000", "12"}
      };
      for (String[] plan : plans) {
        try (PreparedStatement ps =
            c.prepareStatement(
                "INSERT INTO plan (tenant_id, name, description, price_amount_minor, sessions_per_month)"
                    + " VALUES (?, ?, ?, ?, ?) ON CONFLICT (tenant_id, name) DO NOTHING")) {
          ps.setObject(1, tenantId);
          ps.setString(2, plan[0]);
          ps.setString(3, plan[1]);
          ps.setLong(4, Long.parseLong(plan[2]));
          ps.setInt(5, Integer.parseInt(plan[3]));
          ps.executeUpdate();
        }
      }
      try (PreparedStatement ps =
          c.prepareStatement(
              "INSERT INTO tenant_pricing (tenant_id, pay_per_session_amount_minor) VALUES (?, 3500)"
                  + " ON CONFLICT (tenant_id) DO NOTHING")) {
        ps.setObject(1, tenantId);
        ps.executeUpdate();
      }
      c.commit();
      return tenantId;
    }
  }

  /** Salted PBKDF2 through Vert.x's hashing strategy; the plain password is never stored. */
  static String hash(String password) {
    byte[] salt = new byte[32];
    new SecureRandom().nextBytes(salt);
    return HashingStrategy.load()
        .hash("pbkdf2", Map.of(), Base64.getEncoder().encodeToString(salt), password);
  }

  /** Document key convention (ADR-0003): tenant::&lt;tenantId&gt;::exercise::&lt;slug&gt;. */
  static String exerciseKey(UUID tenantId, String slug) {
    return "tenant::" + tenantId + "::exercise::" + slug;
  }

  private static void seedCouchbase(AppConfig.Couchbase config, UUID tenantId, boolean isReset) {
    Cluster cluster =
        Cluster.connect(config.connectionString(), config.user(), config.password().value());
    try {
      Bucket bucket = cluster.bucket(config.bucket());
      try {
        bucket.waitUntilReady(Duration.ofSeconds(15));
      } catch (RuntimeException e) {
        throw new IllegalStateException(
            "Postgres is seeded, but Couchbase is not reachable at "
                + config.connectionString()
                + " (bucket "
                + config.bucket()
                + "). Is it running? See COUCHBASE_SETUP.md.",
            e);
      }
      Collection collection = bucket.defaultCollection();
      if (isReset) {
        collection
            .scan(ScanType.prefixScan("tenant::"), ScanOptions.scanOptions().idsOnly(true))
            .forEach(item -> collection.remove(item.id()));
        System.out.println("Couchbase bucket " + config.bucket() + " cleared.");
      }
      for (Exercise e : EXERCISES) {
        collection.upsert(
            exerciseKey(tenantId, e.slug()),
            Map.of(
                "type", "exercise",
                "tenantId", tenantId.toString(),
                "id", UUID.nameUUIDFromBytes((tenantId + e.slug()).getBytes()).toString(),
                "name", e.name(),
                "muscleGroup", e.muscleGroup(),
                "equipment", e.equipment(),
                "steps", e.steps(),
                "createdAt", Instant.now().toString()));
      }
    } finally {
      cluster.disconnect();
    }
  }
}
