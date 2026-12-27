package com.zac_fuller_fitness.modules.shared.infrastructure;

import com.couchbase.client.core.diagnostics.PingResult;
import com.couchbase.client.core.diagnostics.PingState;
import com.couchbase.client.java.Cluster;
import com.couchbase.client.java.diagnostics.PingOptions;
import com.zac_fuller_fitness.api.config.AppConfig;
import com.zac_fuller_fitness.modules.shared.application.IReadinessCheck;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import java.time.Duration;

/**
 * Pings Couchbase. The cluster handle is created on first use so the service still starts when
 * Couchbase is not running yet; /ready then reports it DOWN instead of the process failing.
 */
public final class CouchbaseReadinessCheck implements IReadinessCheck, AutoCloseable {

  private static final Duration PING_TIMEOUT = Duration.ofSeconds(2);
  private static final Duration WAIT_FOR_CONNECTION = Duration.ofSeconds(4);

  private final Vertx vertx;
  private final AppConfig.Couchbase config;
  private Cluster cluster;

  public CouchbaseReadinessCheck(Vertx vertx, AppConfig.Couchbase config) {
    this.vertx = vertx;
    this.config = config;
  }

  @Override
  public String name() {
    return "couchbase";
  }

  @Override
  public Future<Boolean> check() {
    return vertx
        .<Boolean>executeBlocking(
            () -> {
              // ping() returns normally even when nothing is reachable, so inspect each endpoint.
              // The first call right after start-up must wait for the connection to be established.
              cluster().waitUntilReady(WAIT_FOR_CONNECTION);
              PingResult result = cluster().ping(PingOptions.pingOptions().timeout(PING_TIMEOUT));
              return isEveryEndpointOk(result);
            })
        .recover(error -> Future.succeededFuture(false));
  }

  static boolean isEveryEndpointOk(PingResult result) {
    var endpoints = result.endpoints().values().stream().flatMap(java.util.List::stream).toList();
    return !endpoints.isEmpty() && endpoints.stream().allMatch(e -> e.state() == PingState.OK);
  }

  private synchronized Cluster cluster() {
    if (cluster == null) {
      cluster =
          Cluster.connect(config.connectionString(), config.user(), config.password().value());
    }
    return cluster;
  }

  @Override
  public synchronized void close() {
    if (cluster != null) {
      cluster.disconnect();
    }
  }
}
