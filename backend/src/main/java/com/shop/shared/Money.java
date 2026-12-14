package com.shop.shared;

/**
 * LLD section 2: money is whole paise in a {@code long} (JSON integer; names end in {@code Paise}).
 * 100 paise make one rupee.
 */
public final class Money {

  public static final long PAISE_PER_RUPEE = 100;

  private Money() {}

  public static long rupees(long rupees) {
    return Math.multiplyExact(rupees, PAISE_PER_RUPEE);
  }

  /** Rounds down to a whole rupee: 84_950 paise (₹849.50) becomes 84_900. */
  public static long floorToRupee(long paise) {
    if (paise < 0) {
      throw new IllegalArgumentException("Negative amount: " + paise);
    }
    return paise / PAISE_PER_RUPEE * PAISE_PER_RUPEE;
  }

  /** Rejects negative amounts, which no column allows. */
  public static long requireNotNegative(long paise, String name) {
    if (paise < 0) {
      throw new IllegalArgumentException(name + " must not be negative: " + paise);
    }
    return paise;
  }
}
