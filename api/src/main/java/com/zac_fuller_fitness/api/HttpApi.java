package com.zac_fuller_fitness.api;

import com.zac_fuller_fitness.api.config.AppConfig;
import com.zac_fuller_fitness.modules.shared.api.ProblemHandler;
import com.zac_fuller_fitness.modules.shared.api.Responses;
import com.zac_fuller_fitness.modules.shared.api.TenantRoutes;
import com.zac_fuller_fitness.modules.shared.application.IReadinessCheck;
import com.zac_fuller_fitness.modules.shared.application.ITenantRepository;
import com.zac_fuller_fitness.modules.shared.application.TenantService;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpMethod;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import io.vertx.ext.web.handler.BodyHandler;
import io.vertx.ext.web.handler.CorsHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Builds the HTTP router: trace ids and the central error handler first, then cross-cutting
 * handlers, operational routes and each module's routes. Module routes are registered here so the
 * wiring is in one readable place.
 */
public final class HttpApi {

  /** Request bodies are capped well above the 10 MB image limit so that rule can be reported. */
  private static final long MAX_BODY_BYTES = 12L * 1024 * 1024;

  private HttpApi() {}

  public static Router create(
      Vertx vertx,
      AppConfig config,
      ITenantRepository tenants,
      List<IReadinessCheck> readinessChecks) {
    Router router = Router.router(vertx);
    ProblemHandler.install(router);

    router
        .route()
        .handler(
            CorsHandler.create()
                .addOrigins(List.of(config.http().corsAllowedOrigins().split("\\s*,\\s*")))
                .allowedMethods(
                    Set.of(
                        HttpMethod.GET,
                        HttpMethod.POST,
                        HttpMethod.PUT,
                        HttpMethod.PATCH,
                        HttpMethod.DELETE,
                        HttpMethod.OPTIONS))
                .allowedHeaders(Set.of("Authorization", "Content-Type", "X-Request-Id"))
                .exposedHeaders(Set.of("Location", "Retry-After", "X-Request-Id")));
    router.route().handler(BodyHandler.create().setBodyLimit(MAX_BODY_BYTES));

    router.get("/health").handler(ctx -> Responses.ok(ctx, new JsonObject().put("status", "UP")));
    router.get("/ready").handler(ctx -> ready(ctx, readinessChecks));

    new TenantRoutes(new TenantService(tenants, config.http().defaultTenantSlug()))
        .register(router);

    if (config.http().isSwaggerUiEnabled()) {
      SwaggerUi.register(router);
    }
    return router;
  }

  private static void ready(RoutingContext ctx, List<IReadinessCheck> checks) {
    List<Future<Boolean>> results = new ArrayList<>();
    for (IReadinessCheck check : checks) {
      results.add(check.check());
    }
    Future.all(results)
        .onSuccess(
            all -> {
              JsonObject details = new JsonObject();
              boolean isAllUp = true;
              for (int i = 0; i < checks.size(); i++) {
                boolean isUp = all.resultAt(i);
                isAllUp &= isUp;
                details.put(checks.get(i).name(), isUp ? "UP" : "DOWN");
              }
              JsonObject body =
                  new JsonObject().put("status", isAllUp ? "UP" : "DOWN").put("checks", details);
              if (isAllUp) {
                Responses.ok(ctx, body);
              } else {
                ctx.response()
                    .setStatusCode(503)
                    .putHeader("Content-Type", "application/json")
                    .end(body.encode());
              }
            })
        .onFailure(ctx::fail);
  }
}
