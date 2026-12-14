package com.shop.shared;

import java.util.Objects;
import java.util.UUID;

/**
 * LLD section 2: where an endpoint is marked [key], the browser sends {@code Idempotency-Key}, a UUID created when the
 * form opens and reused on retry. Repeating the same request returns the first result; the same key with other data
 * returns 409 {@code KEY_REUSED}. Each module stores the key with its record (checkout_key, request_id, return ID).
 */
public final class IdempotencyKey {

  public static final String HEADER = "Idempotency-Key";

  private IdempotencyKey() {}

  /** The key from the header; missing or not a UUID is 400. */
  public static UUID parse(String header) {
    if (header == null || header.isBlank()) {
      throw new ApiException(ErrorCode.BAD_REQUEST, "The Idempotency-Key header is required");
    }
    try {
      UUID key = UUID.fromString(header.trim());
      if (!key.toString().equalsIgnoreCase(header.trim())) {
        throw new IllegalArgumentException("not canonical");
      }
      return key;
    } catch (IllegalArgumentException e) {
      throw new ApiException(ErrorCode.BAD_REQUEST, "The Idempotency-Key header must be a UUID");
    }
  }

  /**
   * A repeated key must come with the same data as the first request: compare what LLD section 2 lists (for orders
   * the account, payment method and total; for stock entries the variant, type and quantity; for returns the order
   * and items).
   */
  public static void requireSameRequest(Object first, Object repeated) {
    if (!Objects.equals(first, repeated)) {
      throw new ApiException(ErrorCode.KEY_REUSED);
    }
  }
}
