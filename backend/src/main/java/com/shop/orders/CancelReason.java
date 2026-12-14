package com.shop.orders;

public enum CancelReason {
  EXPIRED, BY_CUSTOMER, BY_ADMIN,
  /** The customer placed a new order instead. */
  REPLACED
}
