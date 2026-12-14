package com.shop.shared;

import org.slf4j.MDC;

public final class RequestId {

  public static final String HEADER = "X-Request-Id";
  public static final String MDC_KEY = "requestId";

  private RequestId() {}

  public static String current() {
    return MDC.get(MDC_KEY);
  }
}
