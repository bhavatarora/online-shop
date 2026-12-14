package com.shop.shared;

import java.util.List;

/**
 * An answer with one of the API error codes. {@code details} is sent to the browser (LLD section 8 lists which
 * codes have details); the message is only for the log.
 */
public class ApiException extends RuntimeException {

  private final ErrorCode code;
  private final transient Object details;
  private final transient List<ApiError.FieldError> fieldErrors;

  public ApiException(ErrorCode code) {
    this(code, code.title(), null);
  }

  public ApiException(ErrorCode code, String message) {
    this(code, message, null);
  }

  public ApiException(ErrorCode code, String message, Object details) {
    this(code, message, details, null);
  }

  private ApiException(ErrorCode code, String message, Object details, List<ApiError.FieldError> fieldErrors) {
    super(message);
    this.code = code;
    this.details = details;
    this.fieldErrors = fieldErrors == null ? null : List.copyOf(fieldErrors);
  }

  /** 422 VALIDATION_FAILED with one entry per field. */
  public static ApiException validation(List<ApiError.FieldError> fieldErrors) {
    return new ApiException(ErrorCode.VALIDATION_FAILED, "Validation failed: " + fieldErrors, null, fieldErrors);
  }

  public static ApiException notFound() {
    return new ApiException(ErrorCode.NOT_FOUND);
  }

  public ErrorCode code() {
    return code;
  }

  public Object details() {
    return details;
  }

  public List<ApiError.FieldError> fieldErrors() {
    return fieldErrors;
  }
}
