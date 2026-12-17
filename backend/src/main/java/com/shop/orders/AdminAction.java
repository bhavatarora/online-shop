package com.shop.orders;

/**
 * What an admin can do with an order in its current state. {@code resend} sends the same parcel again,
 * {@code resendReplacement} packs new items; both use the resend endpoint.
 */
public enum AdminAction {
  confirm, pack, book, ship, attemptFailed, deliver, notDelivered, restock, resend, resendReplacement, correct, cancel
}
