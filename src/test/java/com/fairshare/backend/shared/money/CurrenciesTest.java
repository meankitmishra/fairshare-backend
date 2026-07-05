package com.fairshare.backend.shared.money;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Currency;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Step 4.3 — the single guarded precision chokepoint.
 *
 * <p>Pure unit test, no DB. These precisions are read from java.util.Currency, the same source the
 * 4.1 seed was generated from, so this suite and the DB-side R3 guard verify the same fact from
 * opposite ends (code vs table).
 */
public class CurrenciesTest {

  @ParameterizedTest
  @CsvSource({
    "USD, 2",
    "INR, 2",
    "EUR, 2",
    "GBP, 2",
    "JPY, 0", // zero-decimal currency
    "KWD, 3",
    "BHD, 3", // three-decimal currencies
    "CLF, 4" // four-decimal currency
  })
  void minorUnitDigits_returnsIsoPrecision(String code, int expected) {
    assertEquals(expected, Currencies.minorUnitDigits(Currency.getInstance(code)));
  }

  @Test
  void minorUnitDigits_throwsOnPseudoCurrency() {
    assertThrows(
        IllegalArgumentException.class,
        () -> Currencies.minorUnitDigits(Currency.getInstance("XAU")));
  }

  @Test
  void minorUnitDigits_throwsOnNull() {
    assertThrows(NullPointerException.class, () -> Currencies.minorUnitDigits(null));
  }
}
