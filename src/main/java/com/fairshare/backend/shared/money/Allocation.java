package com.fairshare.backend.shared.money;

import java.util.Arrays;

/**
 * Mathematical layer for distributing integer amounts. Has primitive operations to ensure
 * conservation and fair allocation.
 */
public final class Allocation {
  private Allocation() {}

  /**
   * Distributes the total amount evenly across n parts. * Contract: Leftover minor units are
   * distributed to the lowest indices first. To ensure deterministic results across different
   * systems (client/server), the caller must pass elements in a canonical order (e.g., sorted by
   * UUID).
   *
   * @param total The total minor units to distribute (must be >= 0)
   * @param n The number of parts to divide into (must be >= 1)
   * @return An array of length n containing the exact distributed amounts
   */
  public static long[] distributeEvenly(long total, int n) {
    if (total < 0) {
      throw new IllegalArgumentException("Total for distribution cannot be negative: " + total);
    }
    if (n < 1) {
      throw new IllegalArgumentException("We must distribute to at least 1 part: " + n);
    }
    long base = total / n;
    long remainder = total - (base * n);

    long[] result = new long[n];
    for (int i = 0; i < n; i++) {
      result[i] = base + (i < remainder ? 1 : 0);
    }
    return result;
  }

  /**
   * Distributes the total amount proportionally based on an array of weights. Contract: Leftover
   * minor units are given to those with the largest fractional remainders. Ties are broken
   * explicitly by the original index order (lowest index wins).
   *
   * @param total The total minor units to distribute (must be >= 0)
   * @param weights An array of proportional weights (must be >= 0, and sum > 0)
   * @return An array of length weights.length containing the exact distributed amounts
   */
  public static long[] distributeByWeights(long total, long[] weights) {
    if (total < 0) {
      throw new IllegalArgumentException("Total for distribution cannot be negative: " + total);
    }

    if (weights == null || weights.length == 0) {
      throw new IllegalArgumentException("Weights array cannot be empty");
    }

    long totalWeight = 0;
    for (long weight : weights) {
      if (weight < 0) {
        throw new IllegalArgumentException("Weights can not be negative: " + weight);
      }
      totalWeight = Math.addExact(totalWeight, weight);
    }

    if (totalWeight == 0) {
      throw new IllegalArgumentException("Total sum of weights must be greater than 0");
    }

    int n = weights.length;
    long[] result = new long[n];
    long allocated = 0;

    Frac[] remainders = new Frac[n];
    for (int i = 0; i < n; i++) {
      long numerator = Math.multiplyExact(total, weights[i]);

      long floor = numerator / totalWeight;
      long rem = numerator % totalWeight;

      result[i] = floor;
      allocated += floor;
      remainders[i] = new Frac(i, rem);
    }
    long leftover = total - allocated;

    Arrays.sort(
        remainders,
        (a, b) -> {
          int remCompare = Long.compare(b.rem(), a.rem());
          if (remCompare != 0) {
            return remCompare;
          }
          return Integer.compare(a.idx(), b.idx());
        });

    for (int i = 0; i < leftover; i++) {
      result[remainders[i].idx()] += 1;
    }

    return result;
  }

  private record Frac(int idx, long rem) {}
}
