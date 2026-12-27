package com.zac_fuller_fitness.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zac_fuller_fitness.api.config.AppConfig;
import com.zac_fuller_fitness.api.config.AppConfigTest;
import com.zac_fuller_fitness.modules.shared.application.IReadinessCheck;
import com.zac_fuller_fitness.modules.shared.application.ITenantRepository;
import com.zac_fuller_fitness.modules.shared.domain.Tenant;
import com.zac_fuller_fitness.modules.shared.domain.TenantId;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.client.WebClient;
import io.vertx.junit5.VertxExtension;
import io.vertx.junit5.VertxTestContext;
import java.io.IOException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * End-to-end through the real router with in-memory fakes for the ports: route, use case, port and
 * the standard error format (the PT-E01-S45 slice), plus operational routes and Swagger UI.
 */
@ExtendWith(VertxExtension.class)
class HttpApiTest {

  /** In-memory fake of the tenant port. */
  static final class FakeTenants implements ITenantRepository {
    final Map<String, Tenant> bySlug = new HashMap<>();

    @Override
    public Future<Optional<Tenant>> findBySlug(String slug) {
      return Future.succeededFuture(Optional.ofNullable(bySlug.get(slug)));
    }

    @Override
    public Future<Void> createIfAbsent(String slug, String displayName) {
      bySlug.putIfAbsent(
          slug,
          new Tenant(
              new TenantId(UUID.randomUUID()),
              slug,
              displayName,
              ZoneId.of("Europe/London"),
              Currency.getInstance("GBP")));
      return Future.succeededFuture();
    }
  }

  private static IReadinessCheck check(String name, boolean isUp) {
    return new IReadinessCheck() {
      @Override
      public String name() {
        return name;
      }

      @Override
      public Future<Boolean> check() {
        return Future.succeededFuture(isUp);
      }
    };
  }

  private static AppConfig config(boolean isSwaggerOn) throws IOException {
    Map<String, String> env = AppConfigTest.readEnvFile("dev.env.example");
    env.put("SWAGGER_UI_ENABLED", String.valueOf(isSwaggerOn));
    return AppConfig.load(env);
  }

  private int start(
      Vertx vertx,
      AppConfig config,
      ITenantRepository tenants,
      List<IReadinessCheck> checks,
      VertxTestContext ctx,
      java.util.function.IntConsumer then) {
    vertx
        .createHttpServer()
        .requestHandler(HttpApi.create(vertx, config, tenants, checks))
        .listen(0)
        .onComplete(ctx.succeeding(server -> then.accept(server.actualPort())));
    return 0;
  }

  @Test
  void healthReturnsUpWithoutTouchingAnyDependency(Vertx vertx, VertxTestContext ctx)
      throws IOException {
    start(
        vertx,
        config(false),
        new FakeTenants(),
        List.of(check("postgres", false)),
        ctx,
        port ->
            WebClient.create(vertx)
                .get(port, "localhost", "/health")
                .send()
                .onComplete(
                    ctx.succeeding(
                        response -> {
                          assertEquals(200, response.statusCode());
                          assertEquals("UP", response.bodyAsJsonObject().getString("status"));
                          ctx.completeNow();
                        })));
  }

  @Test
  void readyReports200WhenEverythingIsUpAnd503NamingTheDependencyThatIsDown(
      Vertx vertx, VertxTestContext ctx) throws IOException {
    start(
        vertx,
        config(false),
        new FakeTenants(),
        List.of(check("postgres", true), check("couchbase", false)),
        ctx,
        port ->
            WebClient.create(vertx)
                .get(port, "localhost", "/ready")
                .send()
                .onComplete(
                    ctx.succeeding(
                        response -> {
                          assertEquals(503, response.statusCode());
                          JsonObject body = response.bodyAsJsonObject();
                          assertEquals("DOWN", body.getString("status"));
                          assertEquals("UP", body.getJsonObject("checks").getString("postgres"));
                          assertEquals("DOWN", body.getJsonObject("checks").getString("couchbase"));
                          ctx.completeNow();
                        })));
  }

  @Test
  void tenantEndpointReturnsTheDefaultTenantFromTheUseCaseThroughThePort(
      Vertx vertx, VertxTestContext ctx) throws IOException {
    FakeTenants tenants = new FakeTenants();
    tenants.createIfAbsent("zac", "Zac Fuller Fitness");
    start(
        vertx,
        config(false),
        tenants,
        new ArrayList<>(),
        ctx,
        port ->
            WebClient.create(vertx)
                .get(port, "localhost", "/tenant")
                .send()
                .onComplete(
                    ctx.succeeding(
                        response -> {
                          assertEquals(200, response.statusCode());
                          JsonObject body = response.bodyAsJsonObject();
                          assertEquals("zac", body.getString("slug"));
                          assertEquals("Zac Fuller Fitness", body.getString("displayName"));
                          assertEquals("Europe/London", body.getString("timeZone"));
                          assertEquals("GBP", body.getString("currency"));
                          assertTrue(body.getString("id").matches("[0-9a-f-]{36}"));
                          ctx.completeNow();
                        })));
  }

  @Test
  void unknownTenantIs404TenantNotFoundInTheStandardFormat(Vertx vertx, VertxTestContext ctx)
      throws IOException {
    start(
        vertx,
        config(false),
        new FakeTenants(),
        new ArrayList<>(),
        ctx,
        port ->
            WebClient.create(vertx)
                .get(port, "localhost", "/tenant")
                .send()
                .onComplete(
                    ctx.succeeding(
                        response -> {
                          assertEquals(404, response.statusCode());
                          assertEquals(
                              "application/problem+json", response.getHeader("Content-Type"));
                          assertEquals(
                              "TENANT_NOT_FOUND", response.bodyAsJsonObject().getString("code"));
                          ctx.completeNow();
                        })));
  }

  @Test
  void swaggerUiAndTheContractAreServedWhenEnabled(Vertx vertx, VertxTestContext ctx)
      throws IOException {
    start(
        vertx,
        config(true),
        new FakeTenants(),
        new ArrayList<>(),
        ctx,
        port -> {
          WebClient client = WebClient.create(vertx);
          client
              .get(port, "localhost", "/docs/")
              .send()
              .compose(
                  index -> {
                    assertEquals(200, index.statusCode());
                    assertTrue(index.bodyAsString().contains("SwaggerUIBundle"));
                    return client.get(port, "localhost", "/docs/openapi.yaml").send();
                  })
              .compose(
                  spec -> {
                    assertEquals(200, spec.statusCode());
                    assertTrue(spec.bodyAsString().startsWith("openapi: 3.1.0"));
                    return client.get(port, "localhost", "/docs/swagger-ui-bundle.js").send();
                  })
              .onComplete(
                  ctx.succeeding(
                      bundle -> {
                        assertEquals(200, bundle.statusCode());
                        ctx.completeNow();
                      }));
        });
  }

  @Test
  void swaggerUiIsNotServedWhenDisabledByVariable(Vertx vertx, VertxTestContext ctx)
      throws IOException {
    start(
        vertx,
        config(false),
        new FakeTenants(),
        new ArrayList<>(),
        ctx,
        port ->
            WebClient.create(vertx)
                .get(port, "localhost", "/docs/openapi.yaml")
                .send()
                .onComplete(
                    ctx.succeeding(
                        response -> {
                          assertEquals(404, response.statusCode());
                          ctx.completeNow();
                        })));
  }
}
