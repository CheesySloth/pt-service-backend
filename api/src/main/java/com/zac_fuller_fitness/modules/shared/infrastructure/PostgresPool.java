package com.zac_fuller_fitness.modules.shared.infrastructure;

import com.zac_fuller_fitness.api.config.AppConfig;
import io.vertx.core.Vertx;
import io.vertx.pgclient.PgBuilder;
import io.vertx.pgclient.PgConnectOptions;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.PoolOptions;

public final class PostgresPool {

  private PostgresPool() {}

  public static Pool create(Vertx vertx, AppConfig.Postgres postgres) {
    PgConnectOptions connect =
        new PgConnectOptions()
            .setHost(postgres.host())
            .setPort(postgres.port())
            .setDatabase(postgres.database())
            .setUser(postgres.user())
            .setPassword(postgres.password().value());
    return PgBuilder.pool()
        .with(new PoolOptions().setMaxSize(10))
        .connectingTo(connect)
        .using(vertx)
        .build();
  }
}
