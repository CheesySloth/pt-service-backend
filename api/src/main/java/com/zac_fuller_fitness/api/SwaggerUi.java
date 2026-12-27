package com.zac_fuller_fitness.api;

import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpHeaders;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.StaticHandler;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Serves Swagger UI at /docs and the contract at /docs/openapi.yaml (PT-E01-S07). Registered only
 * when SWAGGER_UI_ENABLED=true, which is off in the hosted environment. The UI assets come from the
 * swagger-ui WebJar; the contract is the repo's openapi.yaml copied onto the classpath at build.
 */
final class SwaggerUi {

  private static final String SPEC_RESOURCE = "/openapi/openapi.yaml";
  private static final String INDEX_RESOURCE = "/swagger/index.html";

  private SwaggerUi() {}

  static void register(Router router) {
    Buffer spec = readResource(SPEC_RESOURCE);
    Buffer index = readResource(INDEX_RESOURCE);
    String webjarRoot = "META-INF/resources/webjars/swagger-ui/" + webjarVersion();

    // Vert.x treats /docs and /docs/ as the same route, so one handler serves both.
    router
        .get("/docs/")
        .handler(
            ctx ->
                ctx.response()
                    .putHeader(HttpHeaders.CONTENT_TYPE, "text/html; charset=utf-8")
                    .end(index));
    router
        .get("/docs/openapi.yaml")
        .handler(
            ctx ->
                ctx.response().putHeader(HttpHeaders.CONTENT_TYPE, "application/yaml").end(spec));
    router.get("/docs/*").handler(StaticHandler.create(webjarRoot).setCachingEnabled(false));
  }

  private static String webjarVersion() {
    try (InputStream in =
        SwaggerUi.class.getResourceAsStream(
            "/META-INF/maven/org.webjars/swagger-ui/pom.properties")) {
      if (in == null) {
        throw new IllegalStateException("swagger-ui WebJar is not on the classpath");
      }
      Properties properties = new Properties();
      properties.load(in);
      return properties.getProperty("version");
    } catch (IOException e) {
      throw new IllegalStateException("Could not read the swagger-ui WebJar version", e);
    }
  }

  private static Buffer readResource(String path) {
    try (InputStream in = SwaggerUi.class.getResourceAsStream(path)) {
      if (in == null) {
        throw new IllegalStateException("Missing classpath resource " + path);
      }
      return Buffer.buffer(in.readAllBytes());
    } catch (IOException e) {
      throw new IllegalStateException("Could not read " + path, e);
    }
  }
}
