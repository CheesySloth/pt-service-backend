package com.zac_fuller_fitness.modules.shared.infrastructure;

import com.zac_fuller_fitness.modules.shared.application.IReadinessCheck;
import io.vertx.core.Future;
import io.vertx.sqlclient.Pool;

public final class PostgresReadinessCheck implements IReadinessCheck {

  private final Pool pool;

  public PostgresReadinessCheck(Pool pool) {
    this.pool = pool;
  }

  @Override
  public String name() {
    return "postgres";
  }

  @Override
  public Future<Boolean> check() {
    return pool.query("SELECT 1")
        .execute()
        .map(rows -> true)
        .recover(error -> Future.succeededFuture(false));
  }
}
