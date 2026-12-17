package com.shop.orders;

import com.shop.customer.CustomerApi.DeliveryAddress;
import com.shop.payments.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/**
 * Orders an admin enters for a customer who ordered by WhatsApp, phone or another way. They follow the website's rules
 * with a list of items instead of a cart, start confirmed, may have a discount, and can go beyond the PIN codes and the
 * cash limit when the admin says so. Stock is never overridden.
 */
public interface OutsideOrdersApi {

  int MAX_QUANTITY = 1000;

  record OutsideOrderLine(UUID variantId, int quantity) {}

  /** {@code email} can be null. */
  record NewCustomer(String name, String phone, @Schema(types = {"string", "null"}) String email) {}

  /** Exactly one of {@code accountId} and {@code newCustomer}; the reference only for DIRECT, the reason only with a discount. */
  record Request(
      UUID accountId, NewCustomer newCustomer, OrderSource source, List<OutsideOrderLine> items, DeliveryAddress address,
      PaymentMethod paymentMethod, String paymentReference, long discountPaise, String discountReason,
      long expectedTotalPaise, boolean overrideLimits) {}

  /** Why an order can still be placed only with {@code overrideLimits}, or not by cash at all. */
  enum Warning { AREA_NOT_SERVED, ABOVE_COD_LIMIT, COD_DISABLED }

  enum LineProblem { NOT_SOLD, NOT_ENOUGH }

  record OutsideOrderQuoteLine(
      UUID variantId, String name,
      @Schema(types = {"string", "null"}) String size,
      @Schema(types = {"string", "null"}) String colour,
      @Schema(types = {"string", "null"}) String sku,
      long mrpPaise, long pricePaise, int quantity, int available,
      @Schema(types = {"string", "null"}) LineProblem problem) {}

  record OutsideOrderQuote(
      List<OutsideOrderQuoteLine> items, long itemsTotalPaise, long discountPaise, long deliveryChargePaise, long totalPaise,
      List<Warning> warnings) {}

  /**
   * What the order would cost now, with what stands in its way. Unknown items are left out.
   *
   * @param pinCode null if no address yet
   */
  OutsideOrderQuote quote(List<OutsideOrderLine> items, String pinCode, PaymentMethod paymentMethod, long discountPaise);

  /** The order number. Repeating the same key gives the same order; with other data, {@code KEY_REUSED}. */
  String place(UUID key, Request request, UUID actorId);
}
