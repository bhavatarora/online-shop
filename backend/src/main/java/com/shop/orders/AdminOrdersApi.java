package com.shop.orders;

import com.shop.delivery.ShipmentStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The admin's handling of an order, found by its number; an unknown number is answered with {@code NOT_FOUND}. Every
 * change locks the order, checks its status ({@code STATUS_CHANGED} if it does not fit) and adds history.
 */
public interface AdminOrdersApi {

  UUID idOf(String number);

  List<AdminAction> allowedActions(UUID orderId);

  void confirm(String number, UUID actorId);

  void pack(String number, UUID actorId);

  void cancel(String number, String note, UUID actorId);

  void book(String number, String courierName, String trackingNumber, String trackingUrl, UUID actorId);

  void ship(String number, Instant pickedUpAt, UUID actorId);

  void attemptFailed(String number, String note, UUID actorId);

  void deliver(String number, LocalDate deliveredOn, UUID actorId);

  /** @param outcome RETURNED or LOST */
  void notDelivered(String number, ShipmentStatus outcome, String note, UUID actorId);

  /** The good items of a returned parcel; the list may be empty when nothing can be sold again. */
  void restock(String number, List<RestockLine> lines, UUID actorId);

  record RestockLine(UUID variantId, int quantity) {}

  void resend(String number, boolean replacement, UUID actorId);

  /**
   * Takes back a step entered by mistake, or changes the delivery date when {@code toStatus} is DELIVERED.
   *
   * @param deliveredOn only for a new delivery date
   */
  void correct(String number, OrderStatus toStatus, LocalDate deliveredOn, String reason, UUID actorId);

  void addNote(String number, String note, UUID actorId);

  /** A paid order that was not delivered: the total without the delivery charge, at most what is left; null otherwise. */
  Long suggestedRefundPaise(UUID orderId);

  /** Refunds a paid order that was not delivered, once per parcel. */
  void refund(String number, long amountPaise, UUID actorId);

  /** The courier has paid the cash it collected for this order's payment. */
  void courierPaid(String number, UUID paymentId, String reference, UUID actorId);

  /** Sends a failed refund of this order through the payment provider again. */
  void retryRefund(String number, UUID refundId, UUID actorId);

  /** The admin transferred a refund of this order by hand. */
  void refundSent(String number, UUID refundId, String transferReference, UUID actorId);
}
