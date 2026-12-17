package com.shop.notification.domain;

import com.shop.notification.NotificationType;
import com.shop.orders.OrderNotice;
import com.shop.orders.OrderNotice.Line;
import java.util.List;
import java.util.stream.Collectors;

/** Every text the shop sends, in the bell and by email, in one place so they read as one voice. */
final class NoticeTexts {


  private NoticeTexts() {}

  /** Title and text of a notice. */
  record Text(NotificationType type, String title, String body) {}

  /** What the customer of an order is told; null if this change tells the customer nothing. */
  static Text forCustomer(OrderNotice n) {
    String number = n.orderNumber();
    return switch (n.type()) {
      case PLACED -> n.payment() == OrderNotice.Payment.COD
          ? new Text(NotificationType.ORDER_PLACED, "Order received", "Thank you for your order " + number
              + ". We will contact you soon to confirm it. Amount to pay on delivery: " + rupees(n.totalPaise()) + ".")
          : new Text(NotificationType.ORDER_PLACED, "Order confirmed", "We have received your payment of "
              + rupees(n.totalPaise()) + ". Your order " + number + " is confirmed.");
      case CONFIRMED -> new Text(NotificationType.ORDER_CONFIRMED, "Order confirmed",
          "Your order " + number + " is confirmed. Please keep " + rupees(n.totalPaise()) + " ready for delivery.");
      case SHIPPED -> new Text(NotificationType.ORDER_SHIPPED, "Order shipped",
          "Your order " + number + " has been shipped with " + n.courier() + ". Tracking number: " + n.trackingNumber() + ".");
      case DELIVERED -> new Text(NotificationType.ORDER_DELIVERED, "Order delivered",
          "Your order " + number + " has been delivered. Thank you for shopping with us.");
      case CANCELLED -> n.refundPaise() > 0
          ? new Text(NotificationType.ORDER_CANCELLED, "Order cancelled", "Your order " + number
              + " has been cancelled. Your refund of " + rupees(n.refundPaise()) + " is being processed.")
          : new Text(NotificationType.ORDER_CANCELLED, "Order cancelled", "Your order " + number
              + " has been cancelled. If any money was taken for it, it will be refunded.");
    };
  }

  /** The shop is told about website orders it must handle: paid online, or cash placed. */
  static Text forShop(OrderNotice n) {
    if (n.type() != OrderNotice.Type.PLACED || !n.website()) {
      return null;
    }
    String payment = switch (n.payment()) {
      case ONLINE -> "paid online";
      case COD -> "cash on delivery";
      case DIRECT -> "paid directly";
    };
    return new Text(NotificationType.NEW_ORDER, "New order",
        "Order " + n.orderNumber() + " for " + rupees(n.totalPaise()) + ", " + payment + ".");
  }

  static Text refundSent(String orderNumber, long amountPaise) {
    return new Text(NotificationType.REFUND_SENT, "Refund sent", "Your refund of " + rupees(amountPaise) + " for order "
        + orderNumber + " has been sent. Your bank may take some time to show it.");
  }

  /** @param variant size and colour, or empty when the product comes in one kind only */
  static Text backInStock(String product, String variant) {
    return new Text(NotificationType.BACK_IN_STOCK, "Back in stock", product + (variant.isEmpty() ? "" : " (" + variant + ")")
        + " is available again. Stock is limited and not reserved.");
  }

  /**
   * The email: a greeting, the text, the items where there are any, and how to reach the shop. Never the address, phone
   * number or payment details of the customer.
   *
   * @param name null for the shop's own emails
   */
  static String email(String name, Text text, List<Line> lines, String link, Contact shop) {
    StringBuilder b = new StringBuilder();
    b.append(name == null || name.isBlank() ? "Hello," : "Hello " + name.trim() + ",").append("\n\n");
    b.append(text.body()).append("\n");
    if (lines != null && !lines.isEmpty()) {
      b.append("\nItems:\n").append(lines.stream().map(NoticeTexts::line).collect(Collectors.joining("\n"))).append("\n");
    }
    b.append("\nDetails: ").append(link).append("\n\n");
    b.append(shop.name()).append("\n").append(shop.email()).append(" · ").append(shop.phone()).append("\n")
        .append(shop.address()).append("\n");
    return b.toString();
  }

  record Contact(String name, String email, String phone, String address) {}

  private static String line(Line l) {
    String kind = variant(l.size(), l.colour());
    return "- " + l.quantity() + " × " + l.name() + (kind.isEmpty() ? "" : " (" + kind + ")");
  }

  /** "M, Blue", "M" or "Blue", or empty for an item that comes in one kind only; both can be null. */
  static String variant(String size, String colour) {
    return java.util.stream.Stream.of(size, colour).filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(", "));
  }

  /**
   * ₹1,299 and ₹1,00,000 as the website shows them, with paise only when there are any: ₹1,299.50. Grouped by hand,
   * because Java's formats cannot group in lakhs.
   */
  static String rupees(long paise) {
    String whole = Long.toString(paise / 100);
    StringBuilder grouped = new StringBuilder();
    int head = whole.length() > 3 ? whole.length() - 3 : 0;
    String rest = whole.substring(0, head);
    for (int i = 0; i < rest.length(); i++) {
      if (i > 0 && (rest.length() - i) % 2 == 0) {
        grouped.append(',');
      }
      grouped.append(rest.charAt(i));
    }
    if (head > 0) {
      grouped.append(',');
    }
    grouped.append(whole.substring(head));
    return "₹" + grouped + (paise % 100 == 0 ? "" : "." + "%02d".formatted(paise % 100));
  }
}
