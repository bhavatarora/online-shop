package com.shop.payments;

public enum RefundMethod {
  /** Sent by the payment provider. */
  PROVIDER,
  /** An admin transfers the money and enters the reference. */
  MANUAL
}
