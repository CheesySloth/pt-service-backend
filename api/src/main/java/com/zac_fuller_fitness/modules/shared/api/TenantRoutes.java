package com.zac_fuller_fitness.modules.shared.api;

import com.zac_fuller_fitness.modules.shared.application.TenantService;
import com.zac_fuller_fitness.modules.shared.domain.Tenant;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;

/** GET /tenant: the thin end-to-end slice (route, use case, port, adapter) from PT-E01-S45. */
public final class TenantRoutes {

  private final TenantService tenantService;

  public TenantRoutes(TenantService tenantService) {
    this.tenantService = tenantService;
  }

  public void register(Router router) {
    router.get("/tenant").handler(this::getTenant);
  }

  private void getTenant(RoutingContext ctx) {
    tenantService
        .getTenant()
        .onSuccess(tenant -> Responses.ok(ctx, toJson(tenant)))
        .onFailure(ctx::fail);
  }

  static JsonObject toJson(Tenant tenant) {
    return new JsonObject()
        .put("id", tenant.id().toString())
        .put("slug", tenant.slug())
        .put("displayName", tenant.displayName())
        .put("timeZone", tenant.timeZone().getId())
        .put("currency", tenant.currency().getCurrencyCode());
  }
}
