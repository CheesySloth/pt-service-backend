package com.zac_fuller_fitness.modules.shared.infrastructure;

import com.zac_fuller_fitness.modules.shared.application.ITenantRepository;
import com.zac_fuller_fitness.modules.shared.domain.Tenant;
import com.zac_fuller_fitness.modules.shared.domain.TenantId;
import io.vertx.core.Future;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.Tuple;
import java.time.ZoneId;
import java.util.Currency;
import java.util.Optional;

public final class PostgresTenantRepository implements ITenantRepository {

  private final Pool pool;

  public PostgresTenantRepository(Pool pool) {
    this.pool = pool;
  }

  @Override
  public Future<Optional<Tenant>> findBySlug(String slug) {
    return pool.preparedQuery(
            "SELECT id, slug, display_name, time_zone, currency FROM tenant"
                + " WHERE slug = $1 AND status = 'ACTIVE'")
        .execute(Tuple.of(slug))
        .map(
            rows -> {
              for (Row row : rows) {
                return Optional.of(
                    new Tenant(
                        new TenantId(row.getUUID("id")),
                        row.getString("slug"),
                        row.getString("display_name"),
                        ZoneId.of(row.getString("time_zone")),
                        Currency.getInstance(row.getString("currency").trim())));
              }
              return Optional.empty();
            });
  }

  @Override
  public Future<Void> createIfAbsent(String slug, String displayName) {
    return pool.preparedQuery(
            "INSERT INTO tenant (slug, display_name) VALUES ($1, $2) ON CONFLICT (slug) DO NOTHING")
        .execute(Tuple.of(slug, displayName))
        .mapEmpty();
  }
}
