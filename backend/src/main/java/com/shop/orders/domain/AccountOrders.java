package com.shop.orders.domain;

import com.shop.orders.AccountOrdersApi;
import com.shop.payments.PaymentsApi;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountOrders implements AccountOrdersApi {

  private final JdbcClient jdbcClient;
  private final PaymentsApi paymentsApi;

  AccountOrders(JdbcClient jdbcClient, PaymentsApi paymentsApi) {
    this.jdbcClient = jdbcClient;
    this.paymentsApi = paymentsApi;
  }

  /**
   * A paid order that was not delivered stays open until it has a refund. Any refund settles it, as on the admin's list
   * of orders needing attention: the refund of an order that was not delivered leaves out the delivery charge on purpose.
   */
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
    List<UUID> payments = jdbcClient.sql("""
            select payment_id from orders.customer_order
            where account_id = :accountId and status = 'NOT_DELIVERED' and payment_id is not null""")
        .param("accountId", accountId).query(UUID.class).list();
    return !paymentsApi.paidWithoutRefund(payments).isEmpty();
  }
}
