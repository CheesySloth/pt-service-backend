package com.zac_fuller_fitness.modules.shared.error;

import java.util.List;
import java.util.Objects;

/**
 * The one exception handlers and use cases throw to produce an expected failure. The central {@link
 * ProblemHandler} turns it into an RFC 9457 response. The detail is shown to the caller, so it must
 * never contain secrets, personal data or internals.
 */
public final class ApiException extends RuntimeException {

  private final ErrorCode code;
  private final List<FieldError> errors;
  private final Integer retryAfterSeconds;

  private ApiException(
      ErrorCode code, String detail, List<FieldError> errors, Integer retryAfterSeconds) {
    super(detail, null, false, false); // no stack trace needed for an expected failure
    this.code = Objects.requireNonNull(code, "code");
    this.errors = List.copyOf(errors);
    this.retryAfterSeconds = retryAfterSeconds;
  }

  public static ApiException of(ErrorCode code, String detail) {
    return new ApiException(code, detail, List.of(), null);
  }

  public static ApiException validation(List<FieldError> errors) {
    return new ApiException(
        ErrorCode.VALIDATION_FAILED, "The request has invalid fields.", errors, null);
  }

  public static ApiException notFound(String detail) {
    return of(ErrorCode.NOT_FOUND, detail);
  }

  public static ApiException conflict(ErrorCode code, String detail) {
    return of(code, detail);
  }

  /** 429. The Retry-After header is mandatory for these, so the seconds are required. */
  public static ApiException tooManyRequests(ErrorCode code, String detail, int retryAfterSeconds) {
    if (retryAfterSeconds < 1) {
      throw new IllegalArgumentException("retryAfterSeconds must be at least 1");
    }
    return new ApiException(code, detail, List.of(), retryAfterSeconds);
  }

  public ErrorCode code() {
    return code;
  }

  public int status() {
    return code.status();
  }

  public List<FieldError> errors() {
    return errors;
  }

  public Integer retryAfterSeconds() {
    return retryAfterSeconds;
  }
}
