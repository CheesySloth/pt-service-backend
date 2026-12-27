package com.zac_fuller_fitness.modules.shared.error;

/**
 * Stable machine-readable error codes (PT-E01-S08). The HTTP status is fixed per code and is always
 * one of the agreed set: 400, 401, 403, 404, 409, 429, 500. Add new codes here, never invent them
 * inline, and list them in docs/api-conventions.md.
 */
public enum ErrorCode {
  MALFORMED_REQUEST(400, "Bad Request"),
  VALIDATION_FAILED(400, "Bad Request"),
  UNAUTHENTICATED(401, "Unauthorized"),
  FORBIDDEN(403, "Forbidden"),
  TENANT_MISMATCH(403, "Forbidden"),
  NOT_FOUND(404, "Not Found"),
  TENANT_NOT_FOUND(404, "Not Found"),
  CONFLICT(409, "Conflict"),
  SLOT_TAKEN(409, "Conflict"),
  EMAIL_ALREADY_REGISTERED(409, "Conflict"),
  TOO_MANY_REQUESTS(429, "Too Many Requests"),
  ACCOUNT_LOCKED(429, "Too Many Requests"),
  INTERNAL_ERROR(500, "Internal Server Error");

  private final int status;
  private final String title;

  ErrorCode(int status, String title) {
    this.status = status;
    this.title = title;
  }

  public int status() {
    return status;
  }

  public String title() {
    return title;
  }
}
