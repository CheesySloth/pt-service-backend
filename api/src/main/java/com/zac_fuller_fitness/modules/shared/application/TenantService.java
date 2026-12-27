package com.zac_fuller_fitness.modules.shared.application;

import com.zac_fuller_fitness.modules.shared.domain.Tenant;
import com.zac_fuller_fitness.modules.shared.error.ApiException;
import com.zac_fuller_fitness.modules.shared.error.ErrorCode;
import io.vertx.core.Future;

/**
 * Use case: which tenant is this request for? In the single-trainer phase it is always the default
 * tenant; subdomain resolution replaces the slug lookup in PT-E01-S49.
 */
public final class TenantService {

  private final ITenantRepository tenants;
  private final String defaultTenantSlug;

  public TenantService(ITenantRepository tenants, String defaultTenantSlug) {
    this.tenants = tenants;
    this.defaultTenantSlug = defaultTenantSlug;
  }

  public Future<Tenant> getTenant() {
    return tenants
        .findBySlug(defaultTenantSlug)
        .map(
            found ->
                found.orElseThrow(
                    () ->
                        ApiException.of(
                            ErrorCode.TENANT_NOT_FOUND, "No trainer matches this host.")));
  }
}
