package com.shop.shared;

public final class Money {

  public static final long PAISE_PER_RUPEE = 100;

  private Money() {}

  public static long rupees(long rupees) {
    return Math.multiplyExact(rupees, PAISE_PER_RUPEE);
  }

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
