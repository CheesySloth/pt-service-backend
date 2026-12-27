package com.zac_fuller_fitness.modules.shared.application;

import io.vertx.core.Future;

/** Port: one dependency the service needs before it can serve traffic (reported by /ready). */
public interface IReadinessCheck {

  /** Stable key used in the /ready response, for example "postgres". */
  String name();

  /** Succeeds with true when the dependency answers, false (never a failed future) when not. */
  Future<Boolean> check();
}
