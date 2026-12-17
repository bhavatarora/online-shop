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
}
