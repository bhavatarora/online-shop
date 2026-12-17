package com.shop.orders;

import java.util.UUID;

public interface AccountOrdersApi {

  /**
   * Something of the account is still going on, so it cannot be deleted: an order from waiting for payment to shipped;
   * one not delivered that was paid and not refunded; a return not accepted or rejected; a refund not sent.
   */
  boolean hasOpenOrders(UUID accountId);
}
