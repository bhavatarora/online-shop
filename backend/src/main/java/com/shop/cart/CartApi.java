package com.shop.cart;

import java.util.Collection;
import java.util.UUID;

public interface CartApi {

  /** With current prices and stock; what the customer's own unpaid order holds counts as available. */
  Cart cart(UUID accountId);

  /** Requires an existing transaction, so items leave the cart together with the order. */
  void removeOrdered(UUID accountId, Collection<UUID> variantIds);

  /** Empties the saved cart, when the customer deletes their account. Requires an existing transaction. */
  void clear(UUID accountId);
}
