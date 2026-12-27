package com.shop.orders;

import com.shop.shared.TenantContext;
import java.util.List;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * Something the customer of an order should be told about. Published in the transaction of the change and handled after
 * it commits; {@code eventId} makes handling it twice harmless. The types are its own, so that a module that only tells
 * people needs nothing else of the orders module.
 *
 * @param website      placed on the website, not entered by an admin
 * @param refundPaise  what is being refunded, for a cancelled order that was paid; otherwise 0
 * @param courier      for SHIPPED only; otherwise null, like {@code trackingNumber}
 */
@NamedInterface("events")
public record OrderNotice(
    UUID eventId, Type type, UUID orderId, String orderNumber, UUID accountId, boolean website, Payment payment,
    long totalPaise, long refundPaise, String courier, String trackingNumber, List<Line> lines, UUID tenantId) {

  public OrderNotice(
      UUID eventId, Type type, UUID orderId, String orderNumber, UUID accountId, boolean website, Payment payment,
      long totalPaise, long refundPaise, String courier, String trackingNumber, List<Line> lines) {
    this(eventId, type, orderId, orderNumber, accountId, website, payment, totalPaise, refundPaise, courier,
        trackingNumber, lines, TenantContext.requireId());
  }

  public enum Type { PLACED, CONFIRMED, SHIPPED, DELIVERED, CANCELLED }

  public enum Payment { ONLINE, COD, DIRECT }

  /** {@code size} and {@code colour} can be null. */
  public record Line(String name, String size, String colour, int quantity) {}
}
