package com.zac_fuller_fitness.api;

import com.zac_fuller_fitness.api.config.AppConfig;
import com.zac_fuller_fitness.modules.shared.application.IReadinessCheck;
import com.zac_fuller_fitness.modules.shared.application.ITenantRepository;
import com.zac_fuller_fitness.modules.shared.infrastructure.CouchbaseReadinessCheck;
import com.zac_fuller_fitness.modules.shared.infrastructure.Migrations;
import com.zac_fuller_fitness.modules.shared.infrastructure.PostgresPool;
import com.zac_fuller_fitness.modules.shared.infrastructure.PostgresReadinessCheck;
import com.zac_fuller_fitness.modules.shared.infrastructure.PostgresTenantRepository;
import io.vertx.core.Vertx;
import io.vertx.sqlclient.Pool;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Entry point: load config (fail fast), migrate the database, wire the modules, start HTTP. */
public class Application {

  private static final Logger LOG = LoggerFactory.getLogger(Application.class);

  public static void main(String[] args) {
    AppConfig config = AppConfig.fromEnv(); // fails fast if a variable is missing or invalid
    LOG.info("Starting with {}", config);

    int migrated = Migrations.run(config.postgres());
    LOG.info("Database migrations applied: {}", migrated);

    Vertx vertx = Vertx.vertx();
    Pool pool = PostgresPool.create(vertx, config.postgres());
    ITenantRepository tenants = new PostgresTenantRepository(pool);
    CouchbaseReadinessCheck couchbase = new CouchbaseReadinessCheck(vertx, config.couchbase());
    List<IReadinessCheck> checks = List.of(new PostgresReadinessCheck(pool), couchbase);

    String slug = config.http().defaultTenantSlug();
    tenants
        .createIfAbsent(slug, displayNameFor(slug))
        .compose(
            ignored ->
                vertx
                    .createHttpServer()
                    .requestHandler(HttpApi.create(vertx, config, tenants, checks))
                    .listen(config.http().port()))
        .onSuccess(server -> LOG.info("HTTP server started on port {}", server.actualPort()))
        .onFailure(
            error -> {
              LOG.error("Startup failed", error);
              vertx.close().onComplete(done -> System.exit(1));
            });

    Runtime.getRuntime()
        .addShutdownHook(
            new Thread(
                () -> {
                  couchbase.close();
                  pool.close();
                  vertx.close();
                }));
  }

  /**
   * The default tenant gets a readable placeholder name; the trainer or seed data sets the real
   * one.
   */
  static String displayNameFor(String slug) {
    return slug.substring(0, 1).toUpperCase(Locale.ROOT) + slug.substring(1);
  }
}
