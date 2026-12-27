package com.shop.orders.domain;

import com.shop.orders.ActorType;
import com.shop.orders.CancelReason;
import com.shop.orders.OrderStatus;
import com.shop.shared.TenantContext;
import com.shop.shared.TenantInfo;
import com.shop.tenant.TenantDirectory;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Orders that were not paid or not confirmed in time give their items back. */
@Component
class OrderExpiry {

  private static final Logger log = LoggerFactory.getLogger(OrderExpiry.class);

  private final OrderStore orderStore;
  private final OrderLifecycle orderLifecycle;
  private final TenantDirectory tenantDirectory;
  private final TransactionTemplate transactionTemplate;
  private final Clock clock;

  OrderExpiry(
      OrderStore orderStore, OrderLifecycle orderLifecycle, TenantDirectory tenantDirectory,
      TransactionTemplate transactionTemplate, Clock clock) {
    this.orderStore = orderStore;
    this.orderLifecycle = orderLifecycle;
    this.tenantDirectory = tenantDirectory;
    this.transactionTemplate = transactionTemplate;
    this.clock = clock;
  }

  /** One transaction per order, so one that fails does not keep the others. */
  @Scheduled(fixedDelayString = "${shop.jobs.expire-orders}", initialDelayString = "${shop.jobs.expire-orders}")
  void expireOrders() {
    for (TenantInfo tenant : tenantDirectory.active()) {
      TenantContext.run(tenant, this::expireTenant);
    }
  }

  private void expireTenant() {
    for (UUID id : orderStore.expired(clock.instant())) {
      try {
        transactionTemplate.executeWithoutResult(tx -> expire(id));
      } catch (RuntimeException e) {
        log.warn("Order {} could not be expired; the next run tries again", id, e);
      }
    }
  }

  private void expire(UUID id) {
    OrderData order = orderStore.lock(id).orElseThrow();
    boolean waiting = order.status() == OrderStatus.AWAITING_PAYMENT || order.status() == OrderStatus.AWAITING_CONFIRMATION;
    if (waiting && order.expiresAt() != null && !order.expiresAt().isAfter(clock.instant())) {
      orderLifecycle.cancel(order, CancelReason.EXPIRED, null, ActorType.SYSTEM, null);
    }
  }
}
