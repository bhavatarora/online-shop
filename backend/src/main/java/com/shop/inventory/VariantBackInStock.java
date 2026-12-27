package com.shop.inventory;

import com.shop.shared.TenantContext;
import java.util.UUID;

/** Published when the available quantity rises from 0 or less to above 0. */
public record VariantBackInStock(UUID variantId, UUID tenantId) {

  public VariantBackInStock(UUID variantId) {
    this(variantId, TenantContext.requireId());
  }
}
