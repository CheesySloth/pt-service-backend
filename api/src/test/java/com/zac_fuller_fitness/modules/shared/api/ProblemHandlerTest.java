package com.zac_fuller_fitness.modules.shared.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zac_fuller_fitness.modules.shared.error.ApiException;
import com.zac_fuller_fitness.modules.shared.error.ErrorCode;
import com.zac_fuller_fitness.modules.shared.error.FieldError;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpServer;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.client.HttpResponse;
import io.vertx.ext.web.client.WebClient;
import io.vertx.ext.web.handler.BodyHandler;
import io.vertx.junit5.VertxExtension;
import io.vertx.junit5.VertxTestContext;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/** Drives a real HTTP server so the whole error contract (PT-E01-S08) is checked end to end. */
@ExtendWith(VertxExtension.class)
class ProblemHandlerTest {

  private WebClient client;
  private int port;

  @BeforeEach
  void startServer(Vertx vertx, VertxTestContext ctx) {
    Router router = Router.router(vertx);
    ProblemHandler.install(router);
    router.route().handler(BodyHandler.create().setBodyLimit(1024));

    router.get("/ok").handler(c -> Responses.ok(c, new JsonObject().put("hello", "world")));
    router
        .post("/things")
        .handler(c -> Responses.created(c, "/things/42", new JsonObject().put("id", 42)));
    router.delete("/things/42").handler(Responses::noContent);
    router
        .post("/echo")
        .handler(
            c -> Responses.ok(c, c.body().asJsonObject())); // throws DecodeException on bad JSON
    router
        .get("/invalid")
        .handler(
            c ->
                c.fail(
                    ApiException.validation(
                        List.of(
                            new FieldError("email", "must be a valid email address"),
                            new FieldError("name", "must be at most 25 characters")))));
    router
        .get("/taken")
        .handler(c -> c.fail(ApiException.conflict(ErrorCode.SLOT_TAKEN, "That slot is taken.")));
    router
        .get("/limited")
        .handler(
            c ->
                c.fail(
                    ApiException.tooManyRequests(
                        ErrorCode.ACCOUNT_LOCKED, "Too many failed logins.", 900)));
    router.get("/denied").handler(c -> c.fail(ApiException.of(ErrorCode.FORBIDDEN, "Wrong role.")));
    router
        .get("/boom")
        .handler(
            c -> {
              throw new IllegalStateException("secret internal detail: jdbc:postgresql://db/pt");
            });

    vertx
        .createHttpServer()
        .requestHandler(router)
        .listen(0)
        .onComplete(
            ctx.succeeding(
                (HttpServer server) -> {
                  port = server.actualPort();
                  client = WebClient.create(vertx);
                  ctx.completeNow();
                }));
  }

  private static JsonObject problem(HttpResponse<Buffer> response) {
    assertEquals("application/problem+json", response.getHeader("Content-Type"));
    JsonObject body = response.bodyAsJsonObject();
    assertEquals("about:blank", body.getString("type"));
    assertNotNull(body.getString("title"));
    assertNotNull(body.getString("code"));
    assertEquals(response.statusCode(), body.getInteger("status"));
    assertFalse(body.getString("traceId").isBlank());
    assertEquals(response.getHeader("X-Request-Id"), body.getString("traceId"));
    return body;
  }

  @Test
  void successCodesFollowTheContract(VertxTestContext ctx) {
    client
        .get(port, "localhost", "/ok")
        .send()
        .compose(
            ok -> {
              assertEquals(200, ok.statusCode());
              return client.post(port, "localhost", "/things").send();
            })
        .compose(
            created -> {
              assertEquals(201, created.statusCode());
              assertEquals("/things/42", created.getHeader("Location"));
              return client.delete(port, "localhost", "/things/42").send();
            })
        .onComplete(
            ctx.succeeding(
                deleted -> {
                  assertEquals(204, deleted.statusCode());
                  assertEquals(null, deleted.body());
                  ctx.completeNow();
                }));
  }

  @Test
  void validationFailureIs400WithFieldErrors(VertxTestContext ctx) {
    client
        .get(port, "localhost", "/invalid")
        .send()
        .onComplete(
            ctx.succeeding(
                response -> {
                  assertEquals(400, response.statusCode());
                  JsonObject body = problem(response);
                  assertEquals("VALIDATION_FAILED", body.getString("code"));
                  assertEquals("/invalid", body.getString("instance"));
                  JsonArray errors = body.getJsonArray("errors");
                  assertEquals(2, errors.size());
                  assertEquals("email", errors.getJsonObject(0).getString("field"));
                  ctx.completeNow();
                }));
  }

  @Test
  void conflictForbiddenAndLockoutUseTheAgreedCodes(VertxTestContext ctx) {
    client
        .get(port, "localhost", "/taken")
        .send()
        .compose(
            taken -> {
              assertEquals(409, taken.statusCode());
              assertEquals("SLOT_TAKEN", problem(taken).getString("code"));
              return client.get(port, "localhost", "/denied").send();
            })
        .compose(
            denied -> {
              assertEquals(403, denied.statusCode());
              assertEquals("FORBIDDEN", problem(denied).getString("code"));
              return client.get(port, "localhost", "/limited").send();
            })
        .onComplete(
            ctx.succeeding(
                limited -> {
                  assertEquals(429, limited.statusCode());
                  assertEquals("900", limited.getHeader("Retry-After"));
                  assertEquals("ACCOUNT_LOCKED", problem(limited).getString("code"));
                  ctx.completeNow();
                }));
  }

  @Test
  void unexpectedErrorsAre500WithNoInternalsInTheResponse(VertxTestContext ctx) {
    client
        .get(port, "localhost", "/boom")
        .send()
        .onComplete(
            ctx.succeeding(
                response -> {
                  assertEquals(500, response.statusCode());
                  JsonObject body = problem(response);
                  assertEquals("INTERNAL_ERROR", body.getString("code"));
                  String raw = response.bodyAsString();
                  assertFalse(raw.contains("secret internal detail"));
                  assertFalse(raw.contains("jdbc"));
                  assertFalse(raw.contains("IllegalStateException"));
                  assertFalse(raw.contains("\tat "));
                  ctx.completeNow();
                }));
  }

  @Test
  void unknownRouteIs404InTheSameFormat(VertxTestContext ctx) {
    client
        .get(port, "localhost", "/nope")
        .send()
        .onComplete(
            ctx.succeeding(
                response -> {
                  assertEquals(404, response.statusCode());
                  assertEquals("NOT_FOUND", problem(response).getString("code"));
                  ctx.completeNow();
                }));
  }

  @Test
  void wrongMethodIsFoldedIntoThe404ContractRatherThanLeakingA405(VertxTestContext ctx) {
    client
        .put(port, "localhost", "/ok")
        .send()
        .onComplete(
            ctx.succeeding(
                response -> {
                  assertEquals(404, response.statusCode());
                  problem(response);
                  ctx.completeNow();
                }));
  }

  @Test
  void malformedJsonIs400(VertxTestContext ctx) {
    client
        .post(port, "localhost", "/echo")
        .putHeader("Content-Type", "application/json")
        .sendBuffer(Buffer.buffer("{not json"))
        .onComplete(
            ctx.succeeding(
                response -> {
                  assertEquals(400, response.statusCode());
                  assertEquals("MALFORMED_REQUEST", problem(response).getString("code"));
                  ctx.completeNow();
                }));
  }

  @Test
  void oversizedBodyIsFoldedInto400(VertxTestContext ctx) {
    client
        .post(port, "localhost", "/echo")
        .putHeader("Content-Type", "application/json")
        .sendBuffer(Buffer.buffer("x".repeat(5000)))
        .onComplete(
            ctx.succeeding(
                response -> {
                  assertEquals(400, response.statusCode());
                  problem(response);
                  ctx.completeNow();
                }));
  }

  @Test
  void aSuppliedTraceIdIsEchoedButAnUnsafeOneIsReplaced(VertxTestContext ctx) {
    client
        .get(port, "localhost", "/nope")
        .putHeader("X-Request-Id", "abc12345-trace")
        .send()
        .compose(
            first -> {
              assertEquals("abc12345-trace", problem(first).getString("traceId"));
              return client
                  .get(port, "localhost", "/nope")
                  .putHeader("X-Request-Id", "bad id with spaces")
                  .send();
            })
        .onComplete(
            ctx.succeeding(
                second -> {
                  assertTrue(problem(second).getString("traceId").matches("^[0-9a-f]{32}$"));
                  ctx.completeNow();
                }));
  }
}
