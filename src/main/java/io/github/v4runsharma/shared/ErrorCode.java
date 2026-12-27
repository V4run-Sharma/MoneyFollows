package io.github.v4runsharma.shared;

import org.springframework.http.HttpStatus;

/** Stable codes that clients can rely on. Later milestones add their own. */
public enum ErrorCode {

  VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "The request is not valid."),
  UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Log in to continue."),
  BAD_CREDENTIALS(HttpStatus.UNAUTHORIZED, "The email or password is wrong."),
  FORBIDDEN(HttpStatus.FORBIDDEN, "You are not allowed to do this."),
  ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, "There is no such account."),
  ACCOUNT_NOT_EMPTY(HttpStatus.CONFLICT, "Only an account with a zero balance can be closed."),
  INVALID_STATUS_CHANGE(HttpStatus.CONFLICT, "The account cannot change to this status."),
  EMAIL_TAKEN(HttpStatus.CONFLICT, "An account with this email already exists."),
  CURRENCY_MISMATCH(HttpStatus.UNPROCESSABLE_CONTENT, "The currencies do not match."),
  BUSY(HttpStatus.SERVICE_UNAVAILABLE, "The system is busy. Try again."),
  INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong.");

  private final HttpStatus status;
  private final String message;

  ErrorCode(HttpStatus status, String message) {
    this.status = status;
    this.message = message;
  }

  public HttpStatus status() {
    return status;
  }

  public String message() {
    return message;
  }

}
