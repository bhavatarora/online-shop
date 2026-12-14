package com.shop.inventory;

import java.util.UUID;

public record StockLine(UUID variantId, int quantity) {

  public StockLine {
    if (variantId == null || quantity < 1) {
      throw new IllegalArgumentException("A stock line needs a variant and a quantity of at least 1");
    }
  }
}
