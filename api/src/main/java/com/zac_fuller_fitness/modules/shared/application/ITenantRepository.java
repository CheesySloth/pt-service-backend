package com.zac_fuller_fitness.modules.shared.application;

import com.zac_fuller_fitness.modules.shared.domain.Tenant;
import io.vertx.core.Future;
import java.util.Optional;

/** Port: where tenants are stored. The Postgres adapter lives in infrastructure. */
public interface ITenantRepository {

  Future<Optional<Tenant>> findBySlug(String slug);

  /** Creates the tenant if the slug is unused. Used to guarantee the default tenant exists. */
  Future<Void> createIfAbsent(String slug, String displayName);
}
