package com.zac_fuller_fitness.modules.shared.domain;

import java.time.ZoneId;
import java.util.Currency;
import java.util.Objects;

/** A trainer's site. The time zone is used for display and for availability and 24-hour rules. */
public record Tenant(
    TenantId id, String slug, String displayName, ZoneId timeZone, Currency currency) {

  public Tenant {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(slug, "slug");
    Objects.requireNonNull(displayName, "displayName");
    Objects.requireNonNull(timeZone, "timeZone");
    Objects.requireNonNull(currency, "currency");
  }
}
