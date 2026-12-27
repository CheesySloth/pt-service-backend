package com.zac_fuller_fitness.modules.shared.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies a tenant (a trainer). Every tenant-scoped repository method takes one explicitly
 * (ADR-0003); there is no ThreadLocal or static holder.
 */
public record TenantId(UUID value) {

  public TenantId {
    Objects.requireNonNull(value, "value");
  }

  public static TenantId of(String text) {
    return new TenantId(UUID.fromString(text));
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
