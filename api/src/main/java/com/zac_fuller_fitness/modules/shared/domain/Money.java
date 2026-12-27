package com.zac_fuller_fitness.modules.shared.domain;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import java.util.Objects;

/**
 * An amount of money in minor units (pence) plus an ISO currency code (PT-E01-S51).
 *
 * <p>No floating point anywhere. Arithmetic is exact and overflow throws. Splitting and pro-rata
 * calculations never gain or lose a penny: {@link #allocate} and {@link #splitProRata} always sum
 * back to the original amount. GBP is the only supported currency for now.
 */
public record Money(long amountMinor, Currency currency) implements Comparable<Money> {

  public static final Currency GBP = Currency.getInstance("GBP");

  public Money {
    Objects.requireNonNull(currency, "currency");
    if (!GBP.equals(currency)) {
      throw new IllegalArgumentException("Unsupported currency " + currency + ": only GBP for now");
    }
  }

  public static Money gbp(long amountMinor) {
    return new Money(amountMinor, GBP);
  }

  public static Money zero() {
    return gbp(0);
  }

  public Money plus(Money other) {
    requireSameCurrency(other);
    return new Money(Math.addExact(amountMinor, other.amountMinor), currency);
  }

  public Money minus(Money other) {
    requireSameCurrency(other);
    return new Money(Math.subtractExact(amountMinor, other.amountMinor), currency);
  }

  public Money negate() {
    return new Money(Math.negateExact(amountMinor), currency);
  }

  public Money times(long factor) {
    return new Money(Math.multiplyExact(amountMinor, factor), currency);
  }

  public boolean isZero() {
    return amountMinor == 0;
  }

  public boolean isNegative() {
    return amountMinor < 0;
  }

  public boolean isPositive() {
    return amountMinor > 0;
  }

  /**
   * Splits this amount in proportion to the weights using the largest-remainder method. The parts
   * always sum to the total, and each part differs from its exact share by less than one penny.
   * When remainders tie, the earlier part gets the extra penny, so the result is deterministic.
   */
  public List<Money> allocate(long... weights) {
    if (weights.length == 0) {
      throw new IllegalArgumentException("At least one weight is required");
    }
    BigInteger totalWeight = BigInteger.ZERO;
    for (long weight : weights) {
      if (weight < 0) {
        throw new IllegalArgumentException("Weights must not be negative");
      }
      totalWeight = totalWeight.add(BigInteger.valueOf(weight));
    }
    if (totalWeight.signum() == 0) {
      throw new IllegalArgumentException("At least one weight must be greater than zero");
    }

    BigInteger total = BigInteger.valueOf(Math.abs(amountMinor));
    long[] shares = new long[weights.length];
    BigInteger[] remainders = new BigInteger[weights.length];
    long allocated = 0;
    for (int i = 0; i < weights.length; i++) {
      BigInteger[] divided =
          total.multiply(BigInteger.valueOf(weights[i])).divideAndRemainder(totalWeight);
      shares[i] = divided[0].longValueExact();
      remainders[i] = divided[1];
      allocated += shares[i];
    }

    long leftover = Math.abs(amountMinor) - allocated;
    Integer[] order = new Integer[weights.length];
    for (int i = 0; i < order.length; i++) {
      order[i] = i;
    }
    Arrays.sort(order, (a, b) -> remainders[b].compareTo(remainders[a]));
    // Stable sort keeps earlier indexes first on ties.
    for (int i = 0; i < leftover; i++) {
      shares[order[i]]++;
    }

    List<Money> parts = new ArrayList<>(weights.length);
    for (long share : shares) {
      parts.add(new Money(amountMinor < 0 ? -share : share, currency));
    }
    return List.copyOf(parts);
  }

  /** Splits into the given number of near-equal parts; extra pennies go to the earliest parts. */
  public List<Money> split(int parts) {
    if (parts < 1) {
      throw new IllegalArgumentException("parts must be at least 1");
    }
    long[] weights = new long[parts];
    Arrays.fill(weights, 1);
    return allocate(weights);
  }

  /**
   * Returns [portion, remainder] where portion is numerator/denominator of this amount, rounded
   * half-up to the nearest penny, and remainder is whatever is left. The two always sum to this
   * amount, which is how partial months and refunds avoid penny drift.
   */
  public List<Money> splitProRata(long numerator, long denominator) {
    if (denominator <= 0) {
      throw new IllegalArgumentException("denominator must be positive");
    }
    if (numerator < 0 || numerator > denominator) {
      throw new IllegalArgumentException("numerator must be between 0 and the denominator");
    }
    BigInteger scaled =
        BigInteger.valueOf(amountMinor).abs().multiply(BigInteger.valueOf(numerator));
    BigInteger[] divided = scaled.divideAndRemainder(BigInteger.valueOf(denominator));
    long portionMinor = divided[0].longValueExact();
    if (divided[1].shiftLeft(1).compareTo(BigInteger.valueOf(denominator)) >= 0) {
      portionMinor++; // half-up
    }
    if (amountMinor < 0) {
      portionMinor = -portionMinor;
    }
    Money portion = new Money(portionMinor, currency);
    return List.of(portion, this.minus(portion));
  }

  @Override
  public int compareTo(Money other) {
    requireSameCurrency(other);
    return Long.compare(amountMinor, other.amountMinor);
  }

  @Override
  public String toString() {
    long abs = Math.abs(amountMinor);
    return (amountMinor < 0 ? "-" : "")
        + currency.getCurrencyCode()
        + " "
        + abs / 100
        + "."
        + String.format("%02d", abs % 100);
  }

  private void requireSameCurrency(Money other) {
    if (!currency.equals(other.currency)) {
      throw new IllegalArgumentException(
          "Currency mismatch: " + currency + " vs " + other.currency);
    }
  }
}
