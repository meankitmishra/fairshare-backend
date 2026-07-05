package com.fairshare.backend.shared.money;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Step 4.1 — verifies the {@code currencies} reference table migration (V2).
 *
 * <p>Boots the application context so Flyway runs exactly as it does in production, then asserts on
 * the migrated schema via an autowired {@link JdbcTemplate}. The Postgres container is managed by
 * Spring through {@code @ServiceConnection}, so it is guaranteed started before any bean (including
 * Flyway). There is no manual container start or JDBC bootstrap here — that was the earlier
 * failure: an unstarted container yields a null JDBC URL, and {@code
 * DriverManager.getConnection(null, ...)} throws NullPointerException.
 *
 * <p><b>Preferred:</b> if you already have a shared integration-test base class (the one your other
 * Spring Boot tests extend), make this test extend it and DELETE the
 * {@code @Container}/{@code @ServiceConnection} block below. That reuses the cached context and the
 * exact container configuration the rest of the suite already uses.
 *
 * <p><b>Testcontainers 2.0 note:</b> {@code PostgreSQLContainer} now lives in {@code
 * org.testcontainers.postgresql} (dependency {@code testcontainers-postgresql}), not the deprecated
 * {@code org.testcontainers.containers} package. {@code @Container} and {@code @Testcontainers}
 * remain in {@code org.testcontainers.junit.jupiter}.
 */
@Testcontainers
@SpringBootTest
class CurrenciesMigrationTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

  @Autowired JdbcTemplate jdbc;

  @Test
  void spot_check_currencies_have_the_expected_precision() {
    Map<String, Integer> expected =
        Map.of(
            "INR",
            2,
            "USD",
            2,
            "EUR",
            2,
            "GBP",
            2,
            "JPY",
            0, // zero-decimal currency
            "BHD",
            3,
            "KWD",
            3, // three-decimal currencies
            "CLF",
            4 // four-decimal currency — proves nothing assumes a max of 3
            );
    for (Map.Entry<String, Integer> e : expected.entrySet()) {
      Integer digits =
          jdbc.queryForObject(
              "SELECT minor_unit_digits FROM currencies WHERE code = ?", Integer.class, e.getKey());
      assertThat(digits).as("minor-unit digits for %s", e.getKey()).isEqualTo(e.getValue());
    }
  }

  @Test
  void seeds_the_full_iso_currency_set() {
    Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM currencies", Integer.class);
    // 218 on JDK 21.0.10; assert a floor rather than an exact count so a benign JDK
    // currency-data refresh doesn't turn an addition into a failing test.
    assertThat(count).isNotNull().isGreaterThanOrEqualTo(200);
  }

  @Test
  void minor_unit_digits_are_within_the_observed_range() {
    Integer min =
        jdbc.queryForObject("SELECT MIN(minor_unit_digits) FROM currencies", Integer.class);
    Integer max =
        jdbc.queryForObject("SELECT MAX(minor_unit_digits) FROM currencies", Integer.class);
    assertThat(min).as("min digits").isNotNull().isGreaterThanOrEqualTo(0);
    assertThat(max).as("max digits").isNotNull().isLessThanOrEqualTo(4);
  }

  /**
   * Risk R3 — the drift guard. The table must agree with {@link java.util.Currency} (the exact
   * source the Money kernel and the precision accessor read) for every real ISO currency. Passes by
   * construction today because the seed was generated from this same source; it exists to fail
   * loudly if the two ever diverge (a hand-edited row, or a JDK bump that changes precision without
   * the seed being regenerated).
   */
  @Test
  void table_matches_java_util_currency_for_every_real_currency() {
    Map<String, Integer> table = new HashMap<>();
    for (Map<String, Object> row :
        jdbc.queryForList("SELECT code, minor_unit_digits FROM currencies")) {
      // code is CHAR(3); ISO codes are exactly 3 chars so no padding, but trim defensively.
      table.put(
          ((String) row.get("code")).trim(), ((Number) row.get("minor_unit_digits")).intValue());
    }

    List<String> mismatches = new ArrayList<>();
    for (Currency cur : Currency.getAvailableCurrencies()) {
      int codeDigits = cur.getDefaultFractionDigits();
      if (codeDigits < 0) {
        continue; // pseudo-currency (XAU, XDR, XTS, ...) — intentionally not seeded
      }
      Integer tableDigits = table.get(cur.getCurrencyCode());
      if (tableDigits == null) {
        mismatches.add(
            cur.getCurrencyCode() + ": present in java.util.Currency, missing from table");
      } else if (!tableDigits.equals(codeDigits)) {
        mismatches.add(
            cur.getCurrencyCode() + ": table=" + tableDigits + " but code=" + codeDigits);
      }
    }

    assertThat(mismatches)
        .as("currencies table must match java.util.Currency; regenerate V2 seed if this fails")
        .isEmpty();
  }
}
