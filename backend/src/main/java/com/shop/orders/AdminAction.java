package com.shop.orders;

/**
 * What an admin can do with an order in its current state. {@code resend} sends the same parcel again,
 * {@code resendReplacement} packs new items; both use the resend endpoint. {@code returnItems} records a return, and
 * {@code refund} refunds a paid order that was not delivered.
 */
public enum AdminAction {
  confirm, pack, book, ship, attemptFailed, deliver, notDelivered, restock, resend, resendReplacement, refund, correct,
  returnItems, cancel
}
