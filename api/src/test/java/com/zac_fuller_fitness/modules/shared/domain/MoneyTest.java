package com.zac_fuller_fitness.modules.shared.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Currency;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

class MoneyTest {

  private static long sum(List<Money> parts) {
    return parts.stream().mapToLong(Money::amountMinor).sum();
  }

  // ---- properties: totals never gain or lose pennies (PT-E01-S51 criterion 5)

  @Property
  void splitIntoEqualPartsAlwaysSumsToTheTotalAndPartsDifferByAtMostOnePenny(
      @ForAll @LongRange(min = -1_000_000_00L, max = 1_000_000_00L) long total,
      @ForAll @IntRange(min = 1, max = 60) int parts) {
    List<Money> split = Money.gbp(total).split(parts);
    assertEquals(parts, split.size());
    assertEquals(total, sum(split));
    long min = split.stream().mapToLong(Money::amountMinor).min().orElseThrow();
    long max = split.stream().mapToLong(Money::amountMinor).max().orElseThrow();
    assertTrue(max - min <= 1, "parts differ by more than a penny: " + split);
  }

  @Property
  void allocationByWeightsSumsToTheTotalAndEachPartIsWithinAPennyOfItsExactShare(
      @ForAll @LongRange(min = 0, max = 1_000_000_00L) long total,
      @ForAll("weights") long[] weights) {
    long weightSum = 0;
    for (long weight : weights) {
      weightSum += weight;
    }
    List<Money> parts = Money.gbp(total).allocate(weights);
    assertEquals(total, sum(parts));
    for (int i = 0; i < weights.length; i++) {
      double exact = (double) total * weights[i] / weightSum;
      assertTrue(Math.abs(parts.get(i).amountMinor() - exact) < 1.0, "part " + i + " of " + parts);
    }
  }

  @Provide
  Arbitrary<long[]> weights() {
    return Arbitraries.longs()
        .between(0, 1000)
        .array(long[].class)
        .ofMinSize(1)
        .ofMaxSize(12)
        .filter(array -> java.util.Arrays.stream(array).sum() > 0);
  }

  @Property
  void proRataPortionAndRemainderAlwaysSumToTheOriginalAmount(
      @ForAll @LongRange(min = -1_000_000_00L, max = 1_000_000_00L) long total,
      @ForAll @IntRange(min = 1, max = 366) int denominator,
      @ForAll @IntRange(min = 0, max = 366) int numeratorSeed) {
    long numerator = numeratorSeed % (denominator + 1);
    List<Money> pair = Money.gbp(total).splitProRata(numerator, denominator);
    assertEquals(total, sum(pair));
  }

  @Property
  void proRataPortionStaysWithinHalfAPennyOfTheExactFraction(
      @ForAll @LongRange(min = 0, max = 1_000_000_00L) long total,
      @ForAll @IntRange(min = 1, max = 366) int denominator,
      @ForAll @IntRange(min = 0, max = 366) int numeratorSeed) {
    long numerator = numeratorSeed % (denominator + 1);
    long portion = Money.gbp(total).splitProRata(numerator, denominator).get(0).amountMinor();
    double exact = (double) total * numerator / denominator;
    assertTrue(Math.abs(portion - exact) <= 0.5 + 1e-6, portion + " vs " + exact);
  }

  @Property
  void aFullMonthPaidInDailySlicesCostsExactlyTheMonthlyPrice(
      @ForAll @LongRange(min = 0, max = 500_00L) long monthly,
      @ForAll @IntRange(min = 28, max = 31) int daysInMonth) {
    // Pro-rata day by day by splitting what is left, so rounding can never accumulate.
    Money remaining = Money.gbp(monthly);
    long charged = 0;
    for (int day = daysInMonth; day >= 1; day--) {
      List<Money> pair = remaining.splitProRata(1, day);
      charged += pair.get(0).amountMinor();
      remaining = pair.get(1);
    }
    assertEquals(monthly, charged);
    assertTrue(remaining.isZero());
  }

  // ---- examples that pin the rounding rules

  @Test
  void threeWaySplitOfTenPenceGivesTheExtraPennyToTheFirstPart() {
    assertEquals(List.of(Money.gbp(4), Money.gbp(3), Money.gbp(3)), Money.gbp(10).split(3));
  }

  @Test
  void allocationFavoursTheLargestRemainder() {
    // 100p over 1:2 is 33.33 and 66.67, so the extra penny goes to the second part.
    assertEquals(List.of(Money.gbp(33), Money.gbp(67)), Money.gbp(100).allocate(1, 2));
  }

  @Test
  void proRataRoundsHalfUp() {
    // 1p * 1/2 = 0.5p -> 1p portion, 0p remainder.
    assertEquals(List.of(Money.gbp(1), Money.gbp(0)), Money.gbp(1).splitProRata(1, 2));
    // 45.00 * 10/30 = 15.00 exactly.
    assertEquals(List.of(Money.gbp(1500), Money.gbp(3000)), Money.gbp(4500).splitProRata(10, 30));
  }

  @Test
  void arithmeticIsExactAndOverflowThrows() {
    assertEquals(Money.gbp(150), Money.gbp(100).plus(Money.gbp(50)));
    assertEquals(Money.gbp(50), Money.gbp(100).minus(Money.gbp(50)));
    assertThrows(ArithmeticException.class, () -> Money.gbp(Long.MAX_VALUE).plus(Money.gbp(1)));
    assertThrows(ArithmeticException.class, () -> Money.gbp(Long.MAX_VALUE).times(2));
  }

  @Test
  void onlyGbpIsSupportedForNow() {
    assertThrows(IllegalArgumentException.class, () -> new Money(100, Currency.getInstance("EUR")));
  }

  @Test
  void invalidSplitsAreRejected() {
    assertThrows(IllegalArgumentException.class, () -> Money.gbp(10).split(0));
    assertThrows(IllegalArgumentException.class, () -> Money.gbp(10).allocate(0, 0));
    assertThrows(IllegalArgumentException.class, () -> Money.gbp(10).allocate(-1, 2));
    assertThrows(IllegalArgumentException.class, () -> Money.gbp(10).splitProRata(3, 2));
    assertThrows(IllegalArgumentException.class, () -> Money.gbp(10).splitProRata(1, 0));
  }

  @Test
  void formatsAsPoundsAndPence() {
    assertEquals("GBP 45.00", Money.gbp(4500).toString());
    assertEquals("GBP 0.05", Money.gbp(5).toString());
    assertEquals("-GBP 1.20", Money.gbp(-120).toString());
  }
}
