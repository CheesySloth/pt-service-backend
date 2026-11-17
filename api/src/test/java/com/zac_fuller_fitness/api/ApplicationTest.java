package com.zac_fuller_fitness.api;

import io.vertx.core.Vertx;
import io.vertx.junit5.VertxExtension;
import io.vertx.junit5.VertxTestContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(VertxExtension.class)
public class ApplicationTest {

  @Test
  void test(Vertx vertx, VertxTestContext testContext) {
    // Placeholder: replace with real tests. Must complete the context or the test times out.
    testContext.completeNow();
  }
}
