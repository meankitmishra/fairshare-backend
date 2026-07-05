package com.fairshare.backend.shared.money;

import java.util.Currency;

public class CurrencyMismatchException extends RuntimeException {
  private final Currency currency1;
  private final Currency currency2;

  public CurrencyMismatchException(Currency currency1, Currency currency2) {
    super(
        String.format(
            "Cannot operate on %s and %s",
            currency1.getCurrencyCode(), currency2.getCurrencyCode()));

    this.currency1 = currency1;
    this.currency2 = currency2;
  }

  // getters for test access and future error handling
  public Currency getCurrency1() {
    return currency1;
  }

  public Currency getCurrency2() {
    return currency2;
  }
}
