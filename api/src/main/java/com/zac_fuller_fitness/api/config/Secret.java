package com.zac_fuller_fitness.api.config;

/** Holds a secret value so it can never be printed or logged by accident. */
public record Secret(String value) {
  @Override
  public String toString() {
    return "****";
  }
}
