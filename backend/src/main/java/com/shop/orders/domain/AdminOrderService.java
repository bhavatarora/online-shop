package com.shop.orders.domain;

import com.shop.delivery.DeliveryApi;
import com.shop.delivery.Shipment;
import com.shop.delivery.ShipmentStatus;
import com.shop.inventory.InventoryApi;
import com.shop.inventory.StockLine;
import com.shop.orders.ActorType;
import com.shop.orders.AdminAction;
import com.shop.orders.AdminOrdersApi;
import com.shop.orders.CancelReason;
import com.shop.orders.OrderNotice;
import com.shop.orders.OrderStatus;
import com.shop.orders.ReturnsApi;
import com.shop.orders.domain.OrderData.Item;
import com.shop.payments.PaymentMethod;
import com.shop.payments.PaymentStatus;
import com.shop.payments.PaymentsApi;
import com.shop.payments.PaymentsApi.RefundRequest;
import com.shop.payments.Refund;
import com.shop.payments.RefundReason;
import com.shop.shared.AccountLock;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin's steps from a placed order to a delivered parcel, and back when a step was a mistake. Every step takes the
 * account lock and then the order row, in the same order as payments and customers do, so two steps on one order happen
 * one after the other and the second sees the status the first left.
 */
@Service
class AdminOrderService implements AdminOrdersApi {

  private static final int NOTE_MAX = 500;
  /** Notes that the parcel keeps too, whose column is shorter. */
  private static final int PARCEL_NOTE_MAX = 300;

  private final OrderStore orderStore;
  private final OrderLifecycle orderLifecycle;
  private final InventoryApi inventoryApi;
  private final PaymentsApi paymentsApi;
  private final DeliveryApi deliveryApi;
  private final ReturnsApi returnsApi;
  private final AccountLock accountLock;
  private final Clock clock;
  private final OrderNotices orderNotices;

  AdminOrderService(
      OrderStore orderStore, OrderLifecycle orderLifecycle, InventoryApi inventoryApi, PaymentsApi paymentsApi,
      DeliveryApi deliveryApi, ReturnsApi returnsApi, AccountLock accountLock, Clock clock, OrderNotices orderNotices) {
    this.orderStore = orderStore;
    this.orderLifecycle = orderLifecycle;
    this.inventoryApi = inventoryApi;
    this.paymentsApi = paymentsApi;
    this.deliveryApi = deliveryApi;
    this.returnsApi = returnsApi;
    this.accountLock = accountLock;
    this.clock = clock;
    this.orderNotices = orderNotices;
  }

  @Override
  @Transactional(readOnly = true)
  public UUID idOf(String number) {
    return orderStore.idOf(number).orElseThrow(ApiException::notFound);
  }

  @Override
  @Transactional(readOnly = true)
  public List<AdminAction> allowedActions(UUID orderId) {
    OrderData o = orderStore.find(orderId).orElseThrow(ApiException::notFound);
    Optional<ShipmentStatus> parcel = deliveryApi.latestShipment(orderId).map(Shipment::status);
    boolean parcelBack = parcel.filter(s -> s == ShipmentStatus.RETURNED).isPresent() && !orderStore.restocked(orderId);
    return switch (o.status()) {
      case AWAITING_PAYMENT -> List.of(AdminAction.cancel);
      case AWAITING_CONFIRMATION -> List.of(AdminAction.confirm, AdminAction.cancel);
      case CONFIRMED -> List.of(AdminAction.pack, AdminAction.cancel);
      case PACKED -> parcel.filter(s -> s == ShipmentStatus.BOOKED).isPresent()
          ? List.of(AdminAction.book, AdminAction.ship, AdminAction.cancel)
          : List.of(AdminAction.book, AdminAction.cancel);
      case SHIPPED -> List.of(AdminAction.attemptFailed, AdminAction.deliver, AdminAction.notDelivered, AdminAction.correct);
      case DELIVERED -> {
        List<AdminAction> actions = new ArrayList<>();
        if (returnsApi.canRecord(orderId)) {
          actions.add(AdminAction.returnItems);
        }
        if (!correctionBlocked(o)) {
          actions.add(AdminAction.correct);
        }
        yield actions;
      }
      case NOT_DELIVERED -> {
        List<AdminAction> actions = new ArrayList<>();
        if (parcelBack) {
          actions.add(AdminAction.restock);
        }
        if (!refunded(o)) {
          if (parcelBack) {
            actions.add(AdminAction.resend);
          }
          actions.add(AdminAction.resendReplacement);
          if (paid(o)) {
            actions.add(AdminAction.refund);
          }
        }
        if (!correctionBlocked(o)) {
          actions.add(AdminAction.correct);
        }
        yield actions;
      }
      case CANCELLED -> List.of();
    };
  }

  @Override
  @Transactional
  public void confirm(String number, UUID actorId) {
    OrderData o = lock(number, OrderStatus.AWAITING_CONFIRMATION);
    inventoryApi.confirm(o.reservationId());
    change(o, OrderStatus.CONFIRMED, null, actorId);
    orderNotices.publish(o, OrderNotice.Type.CONFIRMED);
  }

  @Override
  @Transactional
  public void pack(String number, UUID actorId) {
    OrderData o = lock(number, OrderStatus.CONFIRMED);
    inventoryApi.pack(o.reservationId());
    change(o, OrderStatus.PACKED, null, actorId);
  }

  @Override
  @Transactional
  public void cancel(String number, String note, UUID actorId) {
    String text = text(note, "note", NOTE_MAX);
    OrderData o = lock(number, OrderStatus.AWAITING_PAYMENT, OrderStatus.AWAITING_CONFIRMATION, OrderStatus.CONFIRMED,
        OrderStatus.PACKED);
    orderLifecycle.cancel(o, CancelReason.BY_ADMIN, text, ActorType.ADMIN, actorId);
  }

  @Override
  @Transactional
  public void book(String number, String courierName, String trackingNumber, String trackingUrl, UUID actorId) {
    OrderData o = lock(number, OrderStatus.PACKED);
    deliveryApi.book(o.id(), o.accountId(), courierName, trackingNumber, trackingUrl, actorId);
    Shipment s = deliveryApi.latestShipment(o.id()).orElseThrow();
    note(o, "Parcel booked with " + s.courierName() + ", tracking number " + s.trackingNumber(), actorId);
  }

  @Override
  @Transactional
  public void ship(String number, Instant pickedUpAt, UUID actorId) {
    OrderData o = lock(number, OrderStatus.PACKED);
    deliveryApi.pickedUp(o.id(), pickedUpAt, actorId); // refuses a parcel that is not booked
    change(o, OrderStatus.SHIPPED, null, actorId);
    Shipment parcel = deliveryApi.latestShipment(o.id()).orElseThrow();
    orderNotices.shipped(o, parcel.courierName(), parcel.trackingNumber());
  }

  @Override
  @Transactional
  public void attemptFailed(String number, String note, UUID actorId) {
    String text = text(note, "note", PARCEL_NOTE_MAX);
    OrderData o = lock(number, OrderStatus.SHIPPED);
    deliveryApi.attemptFailed(o.id(), text, actorId);
    note(o, "Delivery attempt failed: " + text, actorId);
  }

  @Override
  @Transactional
  public void deliver(String number, LocalDate deliveredOn, UUID actorId) {
    OrderData o = lock(number, OrderStatus.SHIPPED);
    deliveryApi.delivered(o.id(), deliveredOn, actorId); // checks the date: from the pickup to today
    orderStore.setDeliveredOn(o.id(), deliveredOn);
    if (o.paymentMethod() == PaymentMethod.COD) {
      paymentsApi.codCollected(o.id(), actorId);
    }
    change(o, OrderStatus.DELIVERED, null, actorId);
    orderNotices.publish(o, OrderNotice.Type.DELIVERED);
  }

  @Override
  @Transactional
  public void notDelivered(String number, ShipmentStatus outcome, String note, UUID actorId) {
    String text = text(note, "note", PARCEL_NOTE_MAX);
    OrderData o = lock(number, OrderStatus.SHIPPED);
    deliveryApi.notDelivered(o.id(), outcome, text, actorId);
    orderStore.setNotDeliveredAt(o.id(), clock.instant());
    if (o.paymentMethod() == PaymentMethod.COD) {
      paymentsApi.codNotCollected(o.id(), actorId);
    }
    change(o, OrderStatus.NOT_DELIVERED, (outcome == ShipmentStatus.LOST ? "Lost: " : "Returned: ") + text, actorId);
  }

  @Override
  @Transactional
  public void restock(String number, List<RestockLine> lines, UUID actorId) {
    OrderData o = lock(number, OrderStatus.NOT_DELIVERED);
    if (!parcelCameBack(o) || orderStore.restocked(o.id())) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    List<StockLine> good = restockLines(o, lines == null ? List.of() : lines);
    if (!good.isEmpty()) {
      inventoryApi.returnToStock(o.reservationId(), good);
    }
    orderStore.setRestocked(o.id(), true);
    int pieces = good.stream().mapToInt(StockLine::quantity).sum();
    note(o, pieces == 0 ? "Parcel came back; nothing could be sold again" : "Parcel came back; " + pieces
        + (pieces == 1 ? " item" : " items") + " back in stock", actorId);
  }

  /** Each line is an item of this order, at most once, and no more than was ordered. */
  private List<StockLine> restockLines(OrderData o, List<RestockLine> lines) {
    Map<UUID, Item> items = orderStore.items(o.id()).stream().collect(Collectors.toMap(Item::variantId, Function.identity()));
    List<FieldError> errors = new ArrayList<>();
    Set<UUID> seen = new HashSet<>();
    List<StockLine> good = new ArrayList<>();
    for (int i = 0; i < lines.size(); i++) {
      RestockLine line = lines.get(i);
      Item item = line.variantId() == null ? null : items.get(line.variantId());
      if (item == null || !seen.add(line.variantId())) {
        errors.add(new FieldError("[" + i + "].variantId", "Not an item of this order"));
      } else if (line.quantity() < 0 || line.quantity() > item.quantity()) {
        errors.add(new FieldError("[" + i + "].quantity", "From 0 to " + item.quantity()));
      } else if (line.quantity() > 0) {
        good.add(new StockLine(line.variantId(), line.quantity()));
      }
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    return good;
  }

  @Override
  @Transactional
  public void resend(String number, boolean replacement, UUID actorId) {
    OrderData o = lock(number, OrderStatus.NOT_DELIVERED);
    if (refunded(o)) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    if (replacement) {
      UUID reservationId = inventoryApi.reserve(o.id(), null, orderLifecycle.stockLines(o));
      inventoryApi.confirm(reservationId);
      inventoryApi.pack(reservationId);
      orderStore.setReservation(o.id(), reservationId);
    } else if (!parcelCameBack(o) || orderStore.restocked(o.id())) {
      throw new ApiException(ErrorCode.STATUS_CHANGED); // the same parcel is no longer there to send
    }
    String text = replacement ? "Replacement packed, to be sent again" : "The returned parcel is sent again";
    if (o.paymentMethod() == PaymentMethod.COD) {
      paymentsApi.codPendingAgain(o.id(), text, actorId);
    }
    orderStore.setRestocked(o.id(), false);
    orderStore.setNotDeliveredAt(o.id(), null);
    change(o, OrderStatus.PACKED, text, actorId);
  }

  @Override
  @Transactional
  public void correct(String number, OrderStatus toStatus, LocalDate deliveredOn, String reason, UUID actorId) {
    String text = text(reason, "reason", PARCEL_NOTE_MAX);
    OrderData o = lock(number, OrderStatus.SHIPPED, OrderStatus.DELIVERED, OrderStatus.NOT_DELIVERED);
    if (correctionBlocked(o)) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    if (o.status() == OrderStatus.SHIPPED && toStatus == OrderStatus.PACKED) {
      deliveryApi.undoPickup(o.id(), text, actorId);
      change(o, OrderStatus.PACKED, "Correction: " + text, actorId);
    } else if (o.status() == OrderStatus.DELIVERED && toStatus == OrderStatus.DELIVERED) {
      deliveryApi.correctDeliveryDate(o.id(), deliveredOn, text, actorId);
      orderStore.setDeliveredOn(o.id(), deliveredOn);
      note(o, "Correction: delivered on " + deliveredOn + ", not " + o.deliveredOn() + ". " + text, actorId);
    } else if (o.status() != OrderStatus.SHIPPED && toStatus == OrderStatus.SHIPPED) {
      deliveryApi.undoOutcome(o.id(), text, actorId);
      if (o.status() == OrderStatus.DELIVERED) {
        orderStore.setDeliveredOn(o.id(), null);
      } else {
        orderStore.setNotDeliveredAt(o.id(), null);
      }
      if (o.paymentMethod() == PaymentMethod.COD) {
        paymentsApi.codPendingAgain(o.id(), "Correction: " + text, actorId);
      }
      change(o, OrderStatus.SHIPPED, "Correction: " + text, actorId);
    } else {
      throw ApiException.validation(List.of(new FieldError("toStatus", "Not possible from " + o.status())));
    }
  }

  @Override
  @Transactional
  public void addNote(String number, String note, UUID actorId) {
    String text = text(note, "note", NOTE_MAX);
    note(lock(number), text, actorId);
  }

  @Override
  @Transactional(readOnly = true)
  public Long suggestedRefundPaise(UUID orderId) {
    OrderData o = orderStore.find(orderId).orElseThrow(ApiException::notFound);
    if (o.status() != OrderStatus.NOT_DELIVERED || !paid(o) || refunded(o)) {
      return null;
    }
    return Math.min(o.totalPaise() - o.deliveryChargePaise(), leftPaise(o));
  }

  @Override
  @Transactional
  public void refund(String number, long amountPaise, UUID actorId) {
    if (amountPaise < 1) {
      throw ApiException.validation(List.of(new FieldError("amountPaise", "Enter the amount to refund")));
    }
    OrderData o = lock(number, OrderStatus.NOT_DELIVERED);
    Shipment parcel = deliveryApi.latestShipment(o.id()).orElse(null);
    if (!paid(o) || refunded(o) || parcel == null) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    paymentsApi.refund(new RefundRequest(o.paymentId(), amountPaise, RefundReason.FAILED_DELIVERY, "failed:" + parcel.id(),
        null, actorId));
    note(o, "Refund of " + ReturnService.rupees(amountPaise) + " because it was not delivered", actorId);
  }

  @Override
  @Transactional
  public void courierPaid(String number, UUID paymentId, String reference, UUID actorId) {
    OrderData o = lock(number);
    ownPayment(o, paymentId);
    paymentsApi.codReceived(paymentId, reference, actorId);
    note(o, "Cash received from the courier, reference " + reference.trim(), actorId);
  }

  @Override
  @Transactional
  public void retryRefund(String number, UUID refundId, UUID actorId) {
    OrderData o = lock(number);
    ownRefund(o, refundId);
    paymentsApi.retryRefund(refundId, actorId);
    note(o, "Refund sent to the payment provider again", actorId);
  }

  @Override
  @Transactional
  public void refundSent(String number, UUID refundId, String transferReference, UUID actorId) {
    OrderData o = lock(number);
    Refund refund = ownRefund(o, refundId);
    paymentsApi.refundSentByHand(refundId, transferReference, actorId);
    note(o, "Refund of " + ReturnService.rupees(refund.amountPaise()) + " transferred, reference " + transferReference.trim(),
        actorId);
  }

  /** A payment or refund ID that belongs to another order is answered like one that does not exist. */
  private void ownPayment(OrderData o, UUID paymentId) {
    paymentsApi.payments(o.id()).stream().filter(p -> p.id().equals(paymentId)).findFirst()
        .orElseThrow(ApiException::notFound);
  }

  private Refund ownRefund(OrderData o, UUID refundId) {
    return paymentsApi.refunds(o.id()).stream().filter(r -> r.id().equals(refundId)).findFirst()
        .orElseThrow(ApiException::notFound);
  }

  /** The shop has the money of the payment that counts for the order. */
  private boolean paid(OrderData o) {
    return paymentsApi.payments(o.id()).stream().anyMatch(p -> p.id().equals(o.paymentId())
        && (p.status() == PaymentStatus.PAID || p.status() == PaymentStatus.COLLECTED || p.status() == PaymentStatus.RECEIVED));
  }

  private long leftPaise(OrderData o) {
    return paymentsApi.payments(o.id()).stream().filter(p -> p.id().equals(o.paymentId()))
        .mapToLong(p -> p.amountPaise() - p.refundedPaise()).findFirst().orElse(0);
  }

  /** The order, locked, if it is in one of the statuses; with none given, in any status. */
  private OrderData lock(String number, OrderStatus... statuses) {
    UUID id = idOf(number);
    accountLock.lock(orderStore.find(id).orElseThrow().accountId());
    OrderData o = orderStore.lock(id).orElseThrow();
    if (statuses.length > 0 && !List.of(statuses).contains(o.status())) {
      throw new ApiException(ErrorCode.STATUS_CHANGED);
    }
    return o;
  }

  private void change(OrderData o, OrderStatus to, String note, UUID actorId) {
    orderLifecycle.change(o, to, null, note, ActorType.ADMIN, actorId);
  }

  /** History without a change of status. */
  private void note(OrderData o, String text, UUID actorId) {
    orderStore.addHistory(o.id(), o.status(), o.status(), text, ActorType.ADMIN, actorId);
  }

  private boolean parcelCameBack(OrderData o) {
    return deliveryApi.latestShipment(o.id()).filter(s -> s.status() == ShipmentStatus.RETURNED).isPresent();
  }

  /** Money of the payment that counts has gone back to the customer, or is on its way. */
  private boolean refunded(OrderData o) {
    return o.paymentId() != null && paymentsApi.refunds(o.id()).stream().anyMatch(r -> r.paymentId().equals(o.paymentId()));
  }

  /** What happened after the step would no longer fit it. */
  private boolean correctionBlocked(OrderData o) {
    boolean cashReceived = paymentsApi.payments(o.id()).stream()
        .anyMatch(p -> p.id().equals(o.paymentId()) && p.status() == PaymentStatus.RECEIVED);
    return cashReceived || refunded(o) || orderStore.restocked(o.id()) || orderStore.hasReturns(o.id());
  }

  private static String text(String value, String field, int max) {
    String t = value == null ? "" : value.trim();
    if (t.isEmpty() || t.length() > max) {
      throw ApiException.validation(List.of(new FieldError(field, t.isEmpty() ? "Required" : "At most " + max + " characters")));
    }
    return t;
  }
}
