package com.zac_fuller_fitness.api.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Seed and test-only tooling must call this first (PT-E01-S32). It refuses to run when the
 * configuration points at hosted services or live keys. It looks at the values, not the environment
 * name, so the app itself never branches on the name.
 */
public final class SeedGuard {

  private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "::1");

  private SeedGuard() {}

  public static void assertSafe(AppConfig c) {
    List<String> reasons = new ArrayList<>();
    if (!c.isSeedAllowed()) {
      reasons.add("SEED_ALLOWED is not true");
    }
    if (!LOCAL_HOSTS.contains(c.postgres().host())) {
      reasons.add("POSTGRES_HOST is not a local host");
    }
    if (!c.couchbase().connectionString().contains("localhost")
        && !c.couchbase().connectionString().contains("127.0.0.1")) {
      reasons.add("COUCHBASE_CONNECTION_STRING is not a local host");
    }
    if (c.stripe().secretKey().value().startsWith("sk_live_")) {
      reasons.add("STRIPE_SECRET_KEY is a live key");
    }
    if (!reasons.isEmpty()) {
      throw new IllegalStateException(
          "Refusing to run seed tooling: " + String.join("; ", reasons));
    }
  }
}
