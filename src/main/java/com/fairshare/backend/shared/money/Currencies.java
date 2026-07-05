package com.fairshare.backend.shared.money;

import java.util.Currency;
import java.util.Objects;

public final class Currencies {
  private Currencies() {
    // just to make this un-instantiable
  }

  public static int minorUnitDigits(Currency currency) {
    Objects.requireNonNull(currency, "currency can't be null");
    if (currency.getDefaultFractionDigits() < 0) {
      throw new IllegalArgumentException(
          "Currency " + currency.getCurrencyCode() + " has no minor unit");
    }
    return currency.getDefaultFractionDigits();
  }
}
