package com.shop.shared;

/**
 * An answer with one of the API error codes. {@code details} is sent to the browser (LLD section 8 lists which
 * codes have details); the message is only for the log.
 */
public class ApiException extends RuntimeException {

  private final ErrorCode code;
  private final transient Object details;

  public ApiException(ErrorCode code) {
    this(code, code.title(), null);
  }

  public ApiException(ErrorCode code, String message) {
    this(code, message, null);
  }

  public ApiException(ErrorCode code, String message, Object details) {
    super(message);
    this.code = code;
    this.details = details;
  }

  public ErrorCode code() {
    return code;
  }

  public Object details() {
    return details;
  }

  public static ApiException notFound() {
    return new ApiException(ErrorCode.NOT_FOUND);
  }
}
