package com.shop.inventory;

import java.util.UUID;

public interface StockIntake {

  /** Goods received without an admin typing them in. */
  void receive(UUID variantId, int quantity, String note);
}
