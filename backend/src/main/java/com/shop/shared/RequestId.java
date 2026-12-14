package com.shop.shared;

import org.slf4j.MDC;

/** LLD section 2: every request has an ID in all its log lines and errors. */
public final class RequestId {

  public static final String HEADER = "X-Request-Id";
  public static final String MDC_KEY = "requestId";

  private RequestId() {}

  /** The ID of the request being handled, or null outside a request. */
  public static String current() {
    return MDC.get(MDC_KEY);
  }
}
