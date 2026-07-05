package com.fairshare.backend.shared.money;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

public class AllocationTest {

  private static final int PROPERTY_RUNS = 2_000;

  private static long sum(long[] a) {
    long s = 0;
    for (long x : a) s += x;
    return s;
  }

  private static long[] randomWeights(Random rnd) {
    int n = 1 + rnd.nextInt(20);
    long[] w = new long[n];
    long total;
    do {
      total = 0;
      for (int i = 0; i < n; i++) {
        w[i] = rnd.nextInt(1001);
        total += w[i];
      }
    } while (total == 0);
    return w;
  }

  // for Allocation.distributeEvenly(total,n)
  @Test
  void evenly_largestRemainderGoesToLowestIndices() {
    assertArrayEquals(new long[] {3334, 3333, 3333}, Allocation.distributeEvenly(10000, 3));
  }

  @Test
  void evenly_zeroDecimalCurrency() {
    assertArrayEquals(new long[] {34, 33, 33}, Allocation.distributeEvenly(100, 3));
  }

  @Test
  void evenly_threeDecimalCurrency() {
    assertArrayEquals(new long[] {334, 333, 333}, Allocation.distributeEvenly(1000, 3));
  }

  @Test
  void evenly_singleLeftoverUnitToFirstOnly() {
    assertArrayEquals(new long[] {1, 0, 0}, Allocation.distributeEvenly(1, 3));
  }

  @Test
  void evenly_zeroTotalIsAllZeros() {
    assertArrayEquals(new long[] {0, 0, 0}, Allocation.distributeEvenly(0, 3));
  }

  @Test
  void evenly_singlePartGetsEverything() {
    assertArrayEquals(new long[] {500}, Allocation.distributeEvenly(500, 1));
  }

  // for Allocation.distributeByWeights(total,weights)

  @Test
  void byWeights_LargestRemainderGetTheExtraUnit() {
    assertArrayEquals(
        new long[] {333, 333, 334},
        Allocation.distributeByWeights(1000, new long[] {3333, 3333, 3334}));
  }

  @Test
  void byWeights_proportionalSplit() {
    // weights 3:1:2 of 10000 -> floors 5000/1666/3333, leftover 1 to largest remainder (idx1)
    assertArrayEquals(
        new long[] {5000, 1667, 3333}, Allocation.distributeByWeights(10000, new long[] {3, 1, 2}));
  }

  @Test
  void byWeights_tieBrokenByLowestIndex() {
    assertArrayEquals(
        new long[] {3334, 3333, 3333}, Allocation.distributeByWeights(10000, new long[] {1, 1, 1}));
  }

  // exception based Tests
  @Test
  void evenly_rejectsNegativeTotal() {
    assertThrows(IllegalArgumentException.class, () -> Allocation.distributeEvenly(-100, 3));
  }

  @Test
  void evenly_rejectsNonPositiveParts() {
    assertThrows(IllegalArgumentException.class, () -> Allocation.distributeEvenly(200, 0));
  }

  @Test
  void byWeights_rejectsNegativeTotal() {
    assertThrows(
        IllegalArgumentException.class,
        () -> Allocation.distributeByWeights(-100, new long[] {1, 1, 1}));
  }

  @Test
  void byWeights_rejectsEmptyWeights() {
    assertThrows(
        IllegalArgumentException.class, () -> Allocation.distributeByWeights(100, new long[] {}));
  }

  @Test
  void byWeights_rejectsNegativeWeight() {
    assertThrows(
        IllegalArgumentException.class,
        () -> Allocation.distributeByWeights(100, new long[] {2, -1}));
  }

  @Test
  void byWeights_rejectsZeroWeightSum() {
    assertThrows(
        IllegalArgumentException.class,
        () -> Allocation.distributeByWeights(100, new long[] {0, 0}));
  }

  @Test
  void byWeights_overflowingProductThrows() {
    assertThrows(
        ArithmeticException.class,
        () -> Allocation.distributeByWeights(Long.MAX_VALUE, new long[] {2, 1}));
  }

  // Property Based
  @Test
  void property_evenly_conservesTotal() {
    Random rnd = new Random(1);
    for (int run = 0; run < PROPERTY_RUNS; run++) {
      long total = Math.floorMod(rnd.nextLong(), 1_000_000_000_001L); // 0 .. 1e12
      int n = 1 + rnd.nextInt(500);
      long[] parts = Allocation.distributeEvenly(total, n);
      assertEquals(total, sum(parts), () -> "conservation failed: total=" + total + " n=" + n);
    }
  }

  @Test
  void property_evenly_spreadAtMostOne() {
    Random rnd = new Random(2);
    for (int run = 0; run < PROPERTY_RUNS; run++) {
      long total = Math.floorMod(rnd.nextLong(), 1_000_000_000_001L);
      int n = 1 + rnd.nextInt(500);
      long[] parts = Allocation.distributeEvenly(total, n);
      long max = Arrays.stream(parts).max().getAsLong();
      long min = Arrays.stream(parts).min().getAsLong();
      assertTrue(max - min <= 1, () -> "spread > 1: total=" + total + " n=" + n);
    }
  }

  @Test
  void property_evenly_allPartsNonNegative() {
    Random rnd = new Random(3);
    for (int run = 0; run < PROPERTY_RUNS; run++) {
      long total = Math.floorMod(rnd.nextLong(), 1_000_000_000_001L);
      int n = 1 + rnd.nextInt(500);
      for (long part : Allocation.distributeEvenly(total, n)) {
        assertTrue(part >= 0, () -> "negative part: total=" + total + " n=" + n);
      }
    }
  }

  @Test
  void property_byWeights_conservesTotal() {
    Random rnd = new Random(4);
    for (int run = 0; run < PROPERTY_RUNS; run++) {
      long total = Math.floorMod(rnd.nextLong(), 1_000_001L); // 0 .. 1e6
      long[] weights = randomWeights(rnd);
      assertEquals(
          total,
          sum(Allocation.distributeByWeights(total, weights)),
          () -> "conservation failed: total=" + total + " weights=" + Arrays.toString(weights));
    }
  }

  @Test
  void property_byWeights_allPartsNonNegative() {
    Random rnd = new Random(5);
    for (int run = 0; run < PROPERTY_RUNS; run++) {
      long total = Math.floorMod(rnd.nextLong(), 1_000_001L);
      long[] weights = randomWeights(rnd);
      for (long part : Allocation.distributeByWeights(total, weights)) {
        assertTrue(
            part >= 0,
            () -> "negative part: total=" + total + " weights=" + Arrays.toString(weights));
      }
    }
  }

  /** Weight-monotonicity holds (weakly): a larger weight never gets a strictly smaller share. */
  @Test
  void property_byWeights_isWeaklyMonotonicInWeight() {
    Random rnd = new Random(6);
    for (int run = 0; run < PROPERTY_RUNS; run++) {
      long total = Math.floorMod(rnd.nextLong(), 1_000_001L);
      long[] weights = randomWeights(rnd);
      long[] result = Allocation.distributeByWeights(total, weights);
      for (int i = 0; i < weights.length; i++) {
        for (int j = 0; j < weights.length; j++) {
          if (weights[i] > weights[j]) {
            assertTrue(
                result[i] >= result[j],
                () ->
                    "monotonicity broken: total="
                        + total
                        + " weights="
                        + Arrays.toString(weights)
                        + " result="
                        + Arrays.toString(result));
          }
        }
      }
    }
  }

  @Test
  void property_byWeights_isDeterministic() {
    Random rnd = new Random(7);
    for (int run = 0; run < PROPERTY_RUNS; run++) {
      long total = Math.floorMod(rnd.nextLong(), 1_000_001L);
      long[] weights = randomWeights(rnd);
      assertArrayEquals(
          Allocation.distributeByWeights(total, weights),
          Allocation.distributeByWeights(total, weights),
          () -> "nondeterministic: total=" + total + " weights=" + Arrays.toString(weights));
    }
  }
}
