package com.fairshare.backend.shared.money;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Objects;

public record Money(long minorUnits, Currency currency) implements Comparable<Money> {
  public Money {
    Objects.requireNonNull(currency, "currency can not be null");
    Currencies.minorUnitDigits(currency);
  }

  public static Money of(long minorUnits, String currencyCode) {
    Objects.requireNonNull(currencyCode, "Currency code cannot be null");
    return new Money(minorUnits, Currency.getInstance(currencyCode));
  }

  public static Money of(long minorUnits, Currency currency) {
    return new Money(minorUnits, currency);
  }

  public static Money zero(Currency currency) {
    return new Money(0L, currency);
  }

  public Money add(Money other) {
    requireSameCurrency(other);
    return new Money(Math.addExact(this.minorUnits, other.minorUnits), this.currency);
  }

  public Money subtract(Money other) {
    requireSameCurrency(other);
    return new Money(Math.subtractExact(this.minorUnits, other.minorUnits), this.currency);
  }

  public Money negate() {
    return new Money(Math.negateExact(this.minorUnits), this.currency);
  }

  public boolean isZero() {
    return this.minorUnits == 0;
  }

  public boolean isPositive() {
    return this.minorUnits > 0;
  }

  public boolean isNegative() {
    return this.minorUnits < 0;
  }

  /**
   * Compares this Money to another. Note: ordering is defined only within a single currency;
   * comparing across currencies throws, so the natural ordering isn't total — don't put
   * mixed-currency instances in a TreeSet/sorted() stream.
   */
  @Override
  public int compareTo(Money other) {
    Objects.requireNonNull(other, "Cannot compare to null");
    requireSameCurrency(other);
    return Long.compare(this.minorUnits, other.minorUnits);
  }

  @Override
  public String toString() {
    int fractionDigits = fractionDigits();
    BigDecimal decimalValue = BigDecimal.valueOf(this.minorUnits, fractionDigits);
    return this.currency.getCurrencyCode() + " " + decimalValue.toPlainString();
  }

  private void requireSameCurrency(Money other) {
    if (!this.currency.equals(other.currency)) {
      throw new CurrencyMismatchException(this.currency, other.currency);
    }
  }

  private int fractionDigits() {
    return Currencies.minorUnitDigits(this.currency);
  }
}
