package com.shop.delivery;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Everything after {@code status} can be null. */
public record Shipment(
    UUID id, UUID orderId, ShipmentStatus status, String courierName, String trackingNumber, String trackingUrl,
    Instant pickedUpAt, LocalDate deliveredOn) {}
