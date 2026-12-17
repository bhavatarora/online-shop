package com.shop.orders.domain;

import com.shop.orders.AccountOrdersApi;
import com.shop.payments.PaymentStatus;
import com.shop.payments.PaymentsApi;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountOrders implements AccountOrdersApi {

  private static final Set<PaymentStatus> PAID = Set.of(PaymentStatus.PAID, PaymentStatus.COLLECTED, PaymentStatus.RECEIVED);

  private final JdbcClient jdbcClient;
  private final PaymentsApi paymentsApi;

  AccountOrders(JdbcClient jdbcClient, PaymentsApi paymentsApi) {
    this.jdbcClient = jdbcClient;
    this.paymentsApi = paymentsApi;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean hasOpenOrders(UUID accountId) {
    boolean ordersOrReturns = jdbcClient.sql("""
            select exists (select 1 from orders.customer_order where account_id = :accountId
                           and status not in ('DELIVERED', 'NOT_DELIVERED', 'CANCELLED'))
                or exists (select 1 from orders.return_case where account_id = :accountId
                           and status not in ('ACCEPTED', 'REJECTED'))""")
        .param("accountId", accountId).query(Boolean.class).single();
    if (ordersOrReturns || paymentsApi.hasOpenRefunds(accountId)) {
      return true;
    }
    record NotDelivered(UUID id, UUID paymentId) {}
    List<NotDelivered> notDelivered = jdbcClient.sql("""
            select id, payment_id from orders.customer_order where account_id = :accountId and status = 'NOT_DELIVERED'""")
        .param("accountId", accountId)
        .query((rs, i) -> new NotDelivered(rs.getObject("id", UUID.class), rs.getObject("payment_id", UUID.class))).list();
    return notDelivered.stream().anyMatch(o -> o.paymentId() != null
        && paymentsApi.payments(o.id()).stream().anyMatch(p -> p.id().equals(o.paymentId()) && PAID.contains(p.status()))
        && paymentsApi.refunds(o.id()).stream().noneMatch(r -> r.paymentId().equals(o.paymentId())));
  }
}
