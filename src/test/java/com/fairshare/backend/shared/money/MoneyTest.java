package com.fairshare.backend.shared.money;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Currency;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class MoneyTest {
  private static final Currency USD = Currency.getInstance("USD");
  private static final Currency INR = Currency.getInstance("INR");

  @Nested
  class Group1_FactoriesAndGuards {

    @Test
    void ofString_setsMinorUnitsAndCurrencyCorrectly() {
      Money money = Money.of(100, "USD");
      assertEquals(100, money.minorUnits());
      assertEquals(USD, money.currency());
    }

    @Test
    void zero_createsZeroAmountForCurrency() {
      Money zero = Money.zero(USD);
      assertEquals(0, zero.minorUnits());
      assertTrue(zero.isZero());
      assertEquals(USD, zero.currency());
    }

    @Test
    void constructor_throwsOnNullCurrency() {
      assertThrows(NullPointerException.class, () -> new Money(1, null));
    }

    @Test
    void constructor_throwsOnPseudoCurrency() {
      assertThrows(IllegalArgumentException.class, () -> new Money(1, Currency.getInstance("XAU")));
    }

    @Test
    void ofString_throwsOnUnknownCode() {
      assertThrows(IllegalArgumentException.class, () -> Money.of(1, "ZZZ"));
    }
  }

  @Nested
  class Group2_ArithmeticHappyPath {

    @Test
    void add_sameCurrency() {
      Money m1 = Money.of(100, USD);
      Money m2 = Money.of(200, USD);
      assertEquals(Money.of(300, USD), m1.add(m2));
    }

    @Test
    void subtract_sameCurrency() {
      Money m1 = Money.of(200, USD);
      Money m2 = Money.of(50, USD);
      assertEquals(Money.of(150, USD), m1.subtract(m2));
    }

    @Test
    void negate_invertsSignCorrectly() {
      assertEquals(Money.of(-100, USD), Money.of(100, USD).negate());
      assertEquals(Money.of(100, USD), Money.of(-100, USD).negate());
      assertEquals(Money.of(0, USD), Money.of(0, USD).negate());
    }
  }

  @Nested
  class Group3_ArithmeticGuardsAndOverflow {

    @Test
    void add_overflowThrowsArithmeticException() {
      Money max = Money.of(Long.MAX_VALUE, USD);
      Money one = Money.of(1, USD);
      assertThrows(ArithmeticException.class, () -> max.add(one));
    }

    @Test
    void subtract_overflowThrowsArithmeticException() {
      Money min = Money.of(Long.MIN_VALUE, USD);
      Money one = Money.of(1, USD);
      assertThrows(ArithmeticException.class, () -> min.subtract(one));
    }

    @Test
    void negate_overflowThrowsArithmeticException() {
      Money min = Money.of(Long.MIN_VALUE, USD);
      assertThrows(ArithmeticException.class, min::negate);
    }

    @Test
    void crossCurrency_throwsMismatchExceptionWithCorrectFields() {
      Money usd = Money.of(100, USD);
      Money inr = Money.of(100, INR);

      var ex = assertThrows(CurrencyMismatchException.class, () -> usd.add(inr));

      assertEquals(USD, ex.getCurrency1());
      assertEquals(INR, ex.getCurrency2());
    }

    @Test
    void subtract_crossCurrency_throwsMismatch() {
      assertThrows(
          CurrencyMismatchException.class, () -> Money.of(100, USD).subtract(Money.of(100, INR)));
    }
  }

  @Nested
  class Group4_SignPredicates {

    @ParameterizedTest
    @CsvSource({"-5, false, true,  false", "0,  false, false, true", "5,  true,  false, false"})
    void predicatesEvaluatedCorrectly(long amount, boolean isPos, boolean isNeg, boolean isZero) {
      Money m = Money.of(amount, USD);
      assertEquals(isPos, m.isPositive(), "isPositive failed for " + amount);
      assertEquals(isNeg, m.isNegative(), "isNegative failed for " + amount);
      assertEquals(isZero, m.isZero(), "isZero failed for " + amount);
    }
  }

  @Nested
  class Group5_ToString {

    @ParameterizedTest
    @CsvSource({
      "10000, INR, 'INR 100.00'",
      "100,   JPY, 'JPY 100'",
      "1000,  BHD, 'BHD 1.000'",
      "12345, CLF, 'CLF 1.2345'",
      "-5,    USD, 'USD -0.05'",
      "0,     USD, 'USD 0.00'"
    })
    void formatsPerCurrencyPrecision(long minorUnits, String code, String expected) {
      assertEquals(expected, Money.of(minorUnits, code).toString());
    }
  }

  @Nested
  class Group6_EqualsAndHashCode {

    @Test
    void equality_obeysRecordSemantics() {
      Money m1 = Money.of(100, USD);
      Money m2 = Money.of(100, USD);
      Money differentAmount = Money.of(200, USD);
      Money differentCurrency = Money.of(100, INR);

      // Same state
      assertEquals(m1, m2);
      assertEquals(m1.hashCode(), m2.hashCode());

      // Different state
      assertNotEquals(m1, differentAmount);
      assertNotEquals(m1, differentCurrency);
    }
  }

  @Nested
  class Group7_Comparison {
    @Test
    void compareTo_preventsOverflowTrap() {
      Money massivePositive = new Money(Long.MAX_VALUE, USD);
      Money massiveNegative = new Money(Long.MIN_VALUE, USD);
      assertTrue(
          massivePositive.compareTo(massiveNegative) > 0,
          "Massive positive should be greater than massive negative");
      assertTrue(
          massiveNegative.compareTo(massivePositive) < 0,
          "Massive negative should be less than massive positive");
    }

    @Test
    void compareTo_throwsOnCurrencyMismatch() {
      Money usd = new Money(100, Currency.getInstance("USD"));
      Money inr = new Money(100, Currency.getInstance("INR"));
      assertThrows(CurrencyMismatchException.class, () -> usd.compareTo(inr));
    }

    @Test
    void compareTo_ordersWithinCurrencyAndReturnsZeroWhenEqual() {
      assertTrue(Money.of(100, USD).compareTo(Money.of(200, USD)) < 0);
      assertTrue(Money.of(200, USD).compareTo(Money.of(100, USD)) > 0);
      assertEquals(0, Money.of(100, USD).compareTo(Money.of(100, USD)));
    }
  }
}
