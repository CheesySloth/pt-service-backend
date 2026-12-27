package com.zac_fuller_fitness.modules.shared.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class TenantTimeTest {

  private static final ZoneId LONDON = ZoneId.of("Europe/London");

  @Test
  void summerWallClockTimeIsOneHourAheadOfUtc() {
    Instant nineAm = TenantTime.toInstant(LocalDate.of(2026, 7, 1), LocalTime.of(9, 0), LONDON);
    assertEquals(Instant.parse("2026-07-01T08:00:00Z"), nineAm);
  }

  @Test
  void winterWallClockTimeMatchesUtc() {
    Instant nineAm = TenantTime.toInstant(LocalDate.of(2026, 12, 1), LocalTime.of(9, 0), LONDON);
    assertEquals(Instant.parse("2026-12-01T09:00:00Z"), nineAm);
  }

  @Test
  void aTimeSkippedBySpringForwardMovesForwardByTheGap() {
    // 01:30 on 29 March 2026 does not exist in London; clocks jump from 01:00 to 02:00.
    Instant skipped = TenantTime.toInstant(LocalDate.of(2026, 3, 29), LocalTime.of(1, 30), LONDON);
    assertEquals(Instant.parse("2026-03-29T01:30:00Z"), skipped); // 02:30 BST
  }

  @Test
  void dayLengthFollowsDaylightSavingNotAFixed24Hours() {
    Instant start = TenantTime.startOfDay(LocalDate.of(2026, 3, 29), LONDON);
    Instant next = TenantTime.startOfDay(LocalDate.of(2026, 3, 30), LONDON);
    assertEquals(23 * 3600, next.getEpochSecond() - start.getEpochSecond());
  }

  @Test
  void todayIsTheTenantsDateNotUtcsDate() {
    // 23:30 UTC on 30 June is 00:30 on 1 July in London.
    Clock clock = Clock.fixed(Instant.parse("2026-06-30T23:30:00Z"), ZoneOffset.UTC);
    assertEquals(LocalDate.of(2026, 7, 1), TenantTime.today(clock, LONDON));
  }

  @Test
  void convertsAStoredInstantBackToTenantLocalTime() {
    assertEquals(
        LocalDateTime.of(2026, 7, 1, 9, 0),
        TenantTime.toLocal(Instant.parse("2026-07-01T08:00:00Z"), LONDON));
  }
}
