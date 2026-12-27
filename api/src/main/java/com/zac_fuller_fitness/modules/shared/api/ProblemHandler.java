package com.zac_fuller_fitness.modules.shared.api;

import com.zac_fuller_fitness.modules.shared.error.ApiException;
import com.zac_fuller_fitness.modules.shared.error.ErrorCode;
import com.zac_fuller_fitness.modules.shared.error.FieldError;
import io.vertx.core.Handler;
import io.vertx.core.http.HttpHeaders;
import io.vertx.core.json.DecodeException;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import io.vertx.ext.web.handler.HttpException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Central place where every failure becomes an RFC 9457 {@code application/problem+json} response
 * (PT-E01-S08). Handlers throw {@link ApiException}; anything unexpected becomes a generic 500
 * whose details go to the log under the same traceId and never to the caller.
 *
 * <p>Framework statuses outside the agreed set are folded into it: unknown route or method is 404,
 * any other client error (bad JSON, body too large, wrong media type) is 400, any server error is
 * 500.
 */
public final class ProblemHandler implements Handler<RoutingContext> {

  public static final String TRACE_ID_HEADER = "X-Request-Id";
  public static final String TRACE_ID_KEY = "traceId";
  public static final String CONTENT_TYPE = "application/problem+json";

  private static final Logger LOG = LoggerFactory.getLogger(ProblemHandler.class);
  private static final Pattern SAFE_TRACE_ID = Pattern.compile("^[A-Za-z0-9._-]{8,64}$");

  /**
   * Installs trace id assignment and the failure handling on a router. Call before adding routes.
   */
  public static void install(Router router) {
    router.route().order(-1000).handler(ProblemHandler::assignTraceId);
    ProblemHandler handler = new ProblemHandler();
    router.route().order(-999).failureHandler(handler);
    router.errorHandler(404, handler);
    router.errorHandler(405, handler);
  }

  /** Re-uses a caller-supplied id when it is plain and short, otherwise makes one. */
  static void assignTraceId(RoutingContext ctx) {
    String supplied = ctx.request().getHeader(TRACE_ID_HEADER);
    String traceId =
        supplied != null && SAFE_TRACE_ID.matcher(supplied).matches()
            ? supplied
            : UUID.randomUUID().toString().replace("-", "");
    ctx.put(TRACE_ID_KEY, traceId);
    ctx.response().putHeader(TRACE_ID_HEADER, traceId);
    ctx.next();
  }

  @Override
  public void handle(RoutingContext ctx) {
    if (ctx.response().ended() || ctx.response().headWritten()) {
      return;
    }
    String traceId = ctx.get(TRACE_ID_KEY, UUID.randomUUID().toString().replace("-", ""));
    Throwable failure = ctx.failure();
    ApiException problem = translate(ctx.statusCode(), failure);

    if (problem.status() >= 500) {
      LOG.error(
          "traceId={} {} {} failed unexpectedly",
          traceId,
          ctx.request().method(),
          ctx.request().path(),
          failure);
    } else {
      LOG.debug(
          "traceId={} {} {} -> {} {}",
          traceId,
          ctx.request().method(),
          ctx.request().path(),
          problem.status(),
          problem.code());
    }
    write(ctx, traceId, problem);
  }

  static ApiException translate(int routedStatus, Throwable failure) {
    if (failure instanceof ApiException apiException) {
      return apiException;
    }
    if (failure instanceof DecodeException) {
      return ApiException.of(ErrorCode.MALFORMED_REQUEST, "The request body is not valid JSON.");
    }
    int status = routedStatus;
    if (failure instanceof HttpException httpException) {
      status = httpException.getStatusCode();
    } else if (failure != null) {
      return ApiException.of(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred.");
    }
    return fromStatus(status);
  }

  private static ApiException fromStatus(int status) {
    return switch (status) {
      case 401 -> ApiException.of(ErrorCode.UNAUTHENTICATED, "Authentication is required.");
      case 403 -> ApiException.of(ErrorCode.FORBIDDEN, "You are not allowed to do this.");
      case 404, 405 -> ApiException.of(ErrorCode.NOT_FOUND, "No such resource.");
      case 409 ->
          ApiException.of(ErrorCode.CONFLICT, "The request conflicts with the current state.");
      case 429 ->
          ApiException.tooManyRequests(
              ErrorCode.TOO_MANY_REQUESTS, "Too many requests. Try again later.", 60);
      default -> {
        if (status >= 400 && status < 500) {
          yield ApiException.of(ErrorCode.MALFORMED_REQUEST, "The request could not be processed.");
        }
        yield ApiException.of(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred.");
      }
    };
  }

  static JsonObject body(RoutingContext ctx, String traceId, ApiException problem) {
    JsonObject json =
        new JsonObject()
            .put("type", "about:blank")
            .put("title", problem.code().title())
            .put("status", problem.status())
            .put("detail", problem.getMessage())
            .put("instance", ctx.request().path())
            .put("code", problem.code().name())
            .put(TRACE_ID_KEY, traceId);
    if (!problem.errors().isEmpty()) {
      JsonArray errors = new JsonArray();
      for (FieldError error : problem.errors()) {
        errors.add(new JsonObject().put("field", error.field()).put("message", error.message()));
      }
      json.put("errors", errors);
    }
    return json;
  }

  private static void write(RoutingContext ctx, String traceId, ApiException problem) {
    var response = ctx.response().setStatusCode(problem.status());
    response.putHeader(HttpHeaders.CONTENT_TYPE, CONTENT_TYPE);
    if (problem.retryAfterSeconds() != null) {
      response.putHeader("Retry-After", String.valueOf(problem.retryAfterSeconds()));
    }
    response.end(body(ctx, traceId, problem).encode());
  }
}
