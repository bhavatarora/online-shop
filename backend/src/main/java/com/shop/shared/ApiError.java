package com.shop.shared;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * LLD section 2: errors are {@code application/problem+json} with
 * {@code { status, code, title, requestId, fieldErrors?, details? }}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
    int status, ErrorCode code, String title, String requestId, List<FieldError> fieldErrors, Object details) {

  public record FieldError(String field, String message) {}

  public static ApiError of(ErrorCode code, String requestId) {
    return new ApiError(code.status().value(), code, code.title(), requestId, null, null);
  }
}
