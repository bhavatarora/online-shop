package com.shop.shared.web;

import com.shop.shared.ApiError;
import com.shop.shared.ApiException;
import com.shop.shared.ErrorCode;
import com.shop.shared.RequestId;
import java.sql.SQLTransientConnectionException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Unexpected failures are logged with the request ID and answered without details. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ApiErrorHandler {

  private static final Logger log = LoggerFactory.getLogger(ApiErrorHandler.class);
  private static final MediaType PROBLEM = MediaType.APPLICATION_PROBLEM_JSON;

  static ResponseEntity<ApiError> answer(ApiError error) {
    return ResponseEntity.status(error.status()).contentType(PROBLEM).body(error);
  }

  private static ResponseEntity<ApiError> answer(ErrorCode code) {
    return answer(ApiError.of(code, RequestId.current()));
  }

  @ExceptionHandler(ApiException.class)
  ResponseEntity<ApiError> api(ApiException e) {
    ErrorCode code = e.code();
    if (code == ErrorCode.SERVER_ERROR) {
      log.error("Server error: {}", e.getMessage(), e);
    }
    return answer(new ApiError(
        code.status().value(), code, code.title(), RequestId.current(), e.fieldErrors(), e.details()));
  }

  @ExceptionHandler(BindException.class) // includes MethodArgumentNotValidException
  ResponseEntity<ApiError> invalidBody(BindException e) {
    List<ApiError.FieldError> fields = e.getFieldErrors().stream()
        .map(f -> new ApiError.FieldError(f.getField(), f.getDefaultMessage()))
        .toList();
    return validationFailed(fields);
  }

  @ExceptionHandler(HandlerMethodValidationException.class)
  ResponseEntity<ApiError> invalidParameters(HandlerMethodValidationException e) {
    List<ApiError.FieldError> fields = e.getParameterValidationResults().stream()
        .flatMap(r -> r.getResolvableErrors().stream()
            .map(err -> new ApiError.FieldError(r.getMethodParameter().getParameterName(), err.getDefaultMessage())))
        .toList();
    return validationFailed(fields);
  }

  private static ResponseEntity<ApiError> validationFailed(List<ApiError.FieldError> fields) {
    ErrorCode code = ErrorCode.VALIDATION_FAILED;
    return answer(new ApiError(code.status().value(), code, code.title(), RequestId.current(), fields, null));
  }

  @ExceptionHandler({
      HttpMessageNotReadableException.class,
      MethodArgumentTypeMismatchException.class,
      MissingServletRequestParameterException.class,
      MissingRequestHeaderException.class,
      MissingServletRequestPartException.class,
      MultipartException.class,
      HttpMediaTypeNotSupportedException.class,
      HttpRequestMethodNotSupportedException.class})
  ResponseEntity<ApiError> badRequest(Exception e) {
    log.debug("Bad request: {}", e.getMessage());
    return answer(ErrorCode.BAD_REQUEST);
  }

  /** Photos are the only uploads. */
  @ExceptionHandler(MaxUploadSizeExceededException.class)
  ResponseEntity<ApiError> uploadTooLarge() {
    return answer(ErrorCode.IMAGE_NOT_ACCEPTED);
  }

  @ExceptionHandler(NoResourceFoundException.class)
  ResponseEntity<ApiError> notFound() {
    return answer(ErrorCode.NOT_FOUND);
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  ResponseEntity<ApiError> versionConflict() {
    return answer(ErrorCode.VERSION_CONFLICT);
  }

  /** No database connection was free within the pool's 5 seconds. */
  @ExceptionHandler(CannotCreateTransactionException.class)
  ResponseEntity<ApiError> noConnection(CannotCreateTransactionException e) {
    log.warn("No database connection: {}", e.getMessage());
    return answer(ErrorCode.TRY_AGAIN);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> unexpected(Exception e) {
    if (hasCause(e, SQLTransientConnectionException.class)) {
      log.warn("No database connection: {}", e.getMessage());
      return answer(ErrorCode.TRY_AGAIN);
    }
    log.error("Unexpected error", e);
    return answer(ErrorCode.SERVER_ERROR);
  }

  private static boolean hasCause(Throwable e, Class<? extends Throwable> type) {
    for (Throwable t = e; t != null; t = t.getCause()) {
      if (type.isInstance(t)) {
        return true;
      }
    }
    return false;
  }
}
