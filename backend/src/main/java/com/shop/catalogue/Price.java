package com.shop.catalogue;

import com.shop.shared.Money;

/** The discounted price is rounded down to a whole rupee: ₹999 at 15% is ₹849. */
public final class Price {

  public static final long MIN_MRP_PAISE = 100;
  public static final long MAX_MRP_PAISE = 100_000_000;
  public static final int MAX_DISCOUNT_PERCENT = 90;

  private Price() {}

  public static long of(long mrpPaise, int discountPercent) {
    if (discountPercent == 0) {
      return mrpPaise;
    }
    return Math.multiplyExact(mrpPaise, 100 - discountPercent) / 10_000 * Money.PAISE_PER_RUPEE;
  }
}
