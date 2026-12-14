package com.shop.inventory;

import java.util.UUID;

/** Published when the available quantity rises from 0 or less to above 0. */
public record VariantBackInStock(UUID variantId) {}
