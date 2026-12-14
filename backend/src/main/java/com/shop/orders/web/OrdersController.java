package com.shop.orders.web;

import com.shop.orders.domain.CheckoutService;
import com.shop.orders.domain.CheckoutService.PlaceOrder;
import com.shop.orders.domain.CheckoutService.PlacedOrder;
import com.shop.orders.domain.CheckoutService.Quote;
import com.shop.orders.domain.CustomerOrderService;
import com.shop.orders.domain.CustomerOrderService.Order;
import com.shop.orders.domain.CustomerOrderService.OrderRow;
import com.shop.payments.PaymentMethod;
import com.shop.shared.CurrentUser;
import com.shop.shared.IdempotencyKey;
import com.shop.shared.LoggedInUser;
import com.shop.shared.Page;
import com.shop.shared.PageQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Checkout and my orders")
class OrdersController {

  private final CheckoutService checkoutService;
  private final CustomerOrderService customerOrderService;

  OrdersController(CheckoutService checkoutService, CustomerOrderService customerOrderService) {
    this.checkoutService = checkoutService;
    this.customerOrderService = customerOrderService;
  }

  record QuoteForm(@Schema(types = {"string", "null"}, format = "uuid") UUID addressId) {}

  record OrderForm(
      UUID addressId, PaymentMethod paymentMethod, long expectedTotalPaise,
      @Schema(types = {"string", "null"}) String campaignSource) {}

  record PaymentLink(String paymentUrl) {}

  @PostMapping("/checkout/quote")
  @Operation(summary = "The cart with delivery charge, total and payment methods; with an address, whether we deliver there")
  public Quote quote(@RequestBody QuoteForm form) {
    return checkoutService.quote(CurrentUser.require().accountId(), form.addressId());
  }

  @PostMapping("/orders")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Place an order for the cart; repeating the same key gives the same order")
  public PlacedOrder place(@RequestHeader(IdempotencyKey.HEADER) String key, @RequestBody OrderForm form) {
    LoggedInUser user = CurrentUser.require();
    return checkoutService.place(user.accountId(), user.userId(), IdempotencyKey.parse(key),
        new PlaceOrder(form.addressId(), form.paymentMethod(), form.expectedTotalPaise(), form.campaignSource()));
  }

  @GetMapping("/orders")
  @Operation(summary = "The customer's orders, newest first")
  public Page<OrderRow> orders(@RequestParam(required = false) Integer page) {
    return customerOrderService.orders(CurrentUser.require().accountId(), PageQuery.of(page, PageQuery.PERSONAL_SIZE));
  }

  @GetMapping("/orders/{n}")
  @Operation(summary = "One order")
  public Order order(@PathVariable String n) {
    return customerOrderService.order(CurrentUser.require().accountId(), n);
  }

  @PostMapping("/orders/{n}/cancel")
  @Operation(summary = "Cancel an order that is not packed yet; a paid order is refunded")
  public Order cancel(@PathVariable String n) {
    LoggedInUser user = CurrentUser.require();
    return customerOrderService.cancel(user.accountId(), user.userId(), n);
  }

  @PostMapping("/orders/{n}/payments")
  @Operation(summary = "Pay again, until the time limit of the order")
  public PaymentLink payAgain(@PathVariable String n) {
    return new PaymentLink(customerOrderService.payAgain(CurrentUser.require().accountId(), n));
  }

  @PostMapping("/orders/{n}/payments/check")
  @Operation(summary = "Ask the payment provider about open payments, when the customer comes back from the payment page")
  public Order checkPayment(@PathVariable String n) {
    return customerOrderService.checkPayment(CurrentUser.require().accountId(), n);
  }
}
