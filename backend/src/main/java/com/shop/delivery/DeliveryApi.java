package com.shop.delivery;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Where the shop delivers, what it costs, and the parcels. An order can have several shipments one after the other; the
 * methods always mean the latest one. Changing a shipment requires an existing transaction, and answers
 * {@code STATUS_CHANGED} if the parcel is not in the right status.
 */
public interface DeliveryApi {

  boolean delivers(String pinCode);

  long chargePaise(long itemsTotalPaise);

  /** Adds or reactivates PIN codes. Without a name, a known PIN code keeps its name. */
  void addServiceAreas(List<String> pinCodes, String areaName, UUID actorId);

  boolean noServiceAreasYet();

  Optional<Shipment> latestShipment(UUID orderId);

  /** Books a parcel, or changes the booked one. */
  void book(UUID orderId, UUID accountId, String courierName, String trackingNumber, String trackingUrl, UUID actorId);

  void pickedUp(UUID orderId, Instant at, UUID actorId);

  void attemptFailed(UUID orderId, String note, UUID actorId);

  void delivered(UUID orderId, LocalDate on, UUID actorId);

  /** @param outcome RETURNED or LOST */
  void notDelivered(UUID orderId, ShipmentStatus outcome, String note, UUID actorId);

  /** Does nothing if there is no booked parcel. */
  void cancelBooking(UUID orderId, UUID actorId);

  /** The parcel was not picked up after all. */
  void undoPickup(UUID orderId, String reason, UUID actorId);

  /** The parcel is on its way after all: it was not delivered, returned or lost. */
  void undoOutcome(UUID orderId, String reason, UUID actorId);

  void correctDeliveryDate(UUID orderId, LocalDate on, String reason, UUID actorId);
}
