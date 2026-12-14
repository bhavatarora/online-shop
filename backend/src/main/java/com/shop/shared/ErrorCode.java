package com.shop.shared;

import org.springframework.http.HttpStatus;

/** LLD section 2: the error codes of the API, each with its HTTP status. The UI acts on the code only. */
public enum ErrorCode {
  BAD_REQUEST(HttpStatus.BAD_REQUEST, "The request is not valid"),
  LOGIN_REQUIRED(HttpStatus.UNAUTHORIZED, "Please log in"),
  FORBIDDEN(HttpStatus.FORBIDDEN, "Not allowed"),
  RECENT_LOGIN_REQUIRED(HttpStatus.FORBIDDEN, "Please log in again to do this"),
  NOT_FOUND(HttpStatus.NOT_FOUND, "Not found"),
  VERSION_CONFLICT(HttpStatus.CONFLICT, "Someone else changed this in the meantime"),
  KEY_REUSED(HttpStatus.CONFLICT, "This request key was already used for different data"),
  STATUS_CHANGED(HttpStatus.CONFLICT, "The status has changed in the meantime"),
  SKU_ALREADY_USED(HttpStatus.CONFLICT, "This SKU is already used"),
  PRODUCT_NOT_READY(HttpStatus.CONFLICT, "The product is not ready to be published"),
  LAST_IMAGE(HttpStatus.CONFLICT, "A published product needs at least one photo"),
  STOCK_CHANGED(HttpStatus.CONFLICT, "The stock has changed in the meantime"),
  NOT_ENOUGH_ON_HAND(HttpStatus.CONFLICT, "Not enough on hand"),
  INSUFFICIENT_STOCK(HttpStatus.CONFLICT, "Not enough stock"),
  CART_EMPTY(HttpStatus.CONFLICT, "The cart is empty"),
  ITEM_NOT_SOLD(HttpStatus.CONFLICT, "An item is no longer sold"),
  TOTAL_CHANGED(HttpStatus.CONFLICT, "The total has changed"),
  AREA_NOT_SERVED(HttpStatus.CONFLICT, "We do not deliver to this PIN code yet"),
  PAYMENT_METHOD_NOT_ALLOWED(HttpStatus.CONFLICT, "This payment method is not available"),
  ORDER_EXPIRED(HttpStatus.CONFLICT, "The order has expired"),
  REFUND_TOO_HIGH(HttpStatus.CONFLICT, "The refund is more than the amount left"),
  RETURN_NOT_ALLOWED(HttpStatus.CONFLICT, "A return is not allowed for this order"),
  ITEM_AVAILABLE(HttpStatus.CONFLICT, "The item is available"),
  ACCOUNT_HAS_OPEN_ORDERS(HttpStatus.CONFLICT, "The account has open orders, returns or refunds"),
  VALIDATION_FAILED(HttpStatus.UNPROCESSABLE_CONTENT, "Some fields are not valid"),
  IMAGE_NOT_ACCEPTED(HttpStatus.UNPROCESSABLE_CONTENT, "The image is not accepted"),
  TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "Too many requests"),
  TRY_AGAIN(HttpStatus.SERVICE_UNAVAILABLE, "The shop is busy, please try again"),
  /** Unexpected failure; the details are only in the log, under the request ID. */
  SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong");

  private final HttpStatus status;
  private final String title;

  ErrorCode(HttpStatus status, String title) {
    this.status = status;
    this.title = title;
  }

  public HttpStatus status() {
    return status;
  }

  public String title() {
    return title;
  }
}
