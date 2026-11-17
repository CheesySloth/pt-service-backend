package com.zac_fuller_fitness.api;

import com.zac_fuller_fitness.api.config.AppConfig;
import io.vertx.core.Vertx;

public class Application {

  public static void main(String[] args) {
    AppConfig config = AppConfig.fromEnv(); // fails fast if a variable is missing or invalid
    System.out.println("Starting with " + config);

    Vertx vertx = Vertx.vertx();
    vertx.createHttpServer().requestHandler(req -> {
      req.response()
        .putHeader("content-type", "text/plain")
        .end("Hello from Vert.x!");
    }).listen(config.http().port()).onSuccess(http -> {
      System.out.println("HTTP server started on port " + http.actualPort());
    });
  }
}
