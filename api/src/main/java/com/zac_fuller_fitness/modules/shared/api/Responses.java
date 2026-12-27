package com.zac_fuller_fitness.modules.shared.api;

import io.vertx.core.http.HttpHeaders;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

/** Success responses with the agreed status codes (PT-E01-S08): 200, 201 + Location, 204. */
public final class Responses {

  private static final String JSON = "application/json";

  private Responses() {}

  /** GET, PUT and PATCH: 200 with the (updated) body. */
  public static void ok(RoutingContext ctx, JsonObject body) {
    ctx.response().setStatusCode(200).putHeader(HttpHeaders.CONTENT_TYPE, JSON).end(body.encode());
  }

  /** POST that creates something: 201, the Location header and the created body. */
  public static void created(RoutingContext ctx, String location, JsonObject body) {
    ctx.response()
        .setStatusCode(201)
        .putHeader(HttpHeaders.LOCATION, location)
        .putHeader(HttpHeaders.CONTENT_TYPE, JSON)
        .end(body.encode());
  }

  /** DELETE: 204 with no body. */
  public static void noContent(RoutingContext ctx) {
    ctx.response().setStatusCode(204).end();
  }
}
