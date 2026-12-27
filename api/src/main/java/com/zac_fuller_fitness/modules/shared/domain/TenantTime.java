package com.zac_fuller_fitness.modules.shared.domain;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Time conventions (PT-E01-S51). Everything is stored and compared as an {@link Instant} (UTC,
 * timestamptz in Postgres). The tenant's time zone is used only to display times and to evaluate
 * wall-clock rules such as availability hours and the 24-hour cancellation window. Code never calls
 * {@code Instant.now()} directly: it asks an injected {@link Clock}.
 */
public final class TenantTime {

  private TenantTime() {}

  public static LocalDateTime toLocal(Instant instant, ZoneId tenantZone) {
    return LocalDateTime.ofInstant(instant, tenantZone);
  }

  /**
   * Converts a tenant wall-clock time to an instant. A time skipped by a spring-forward gap moves
   * forward by the length of the gap, and an ambiguous autumn time takes the earlier offset.
   */
  public static Instant toInstant(LocalDate date, LocalTime time, ZoneId tenantZone) {
    return ZonedDateTime.of(date, time, tenantZone).toInstant();
  }

  public static LocalDate today(Clock clock, ZoneId tenantZone) {
    return LocalDate.ofInstant(clock.instant(), tenantZone);
  }

  /** The first instant of the given tenant-local day (not always 00:00 UTC, and DST-safe). */
  public static Instant startOfDay(LocalDate date, ZoneId tenantZone) {
    return date.atStartOfDay(tenantZone).toInstant();
  }
}
