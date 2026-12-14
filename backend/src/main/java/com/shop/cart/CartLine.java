package com.shop.cart;

import java.util.UUID;

public record CartLine(UUID variantId, int quantity) {}
