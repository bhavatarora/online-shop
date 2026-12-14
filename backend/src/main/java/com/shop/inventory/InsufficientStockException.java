package com.shop.inventory;

import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import java.util.List;
import java.util.UUID;

/** Names every variant that is short, not only the first one. */
public class InsufficientStockException extends ApiException {

  public record Details(List<UUID> variantIds) {}

  public InsufficientStockException(List<UUID> variantIds) {
    super(ErrorCode.INSUFFICIENT_STOCK, "Not enough stock: " + variantIds, new Details(List.copyOf(variantIds)));
  }
}
