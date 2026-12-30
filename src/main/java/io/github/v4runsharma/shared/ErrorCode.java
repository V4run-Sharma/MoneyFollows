package io.github.v4runsharma.shared;

import org.springframework.http.HttpStatus;

/** Stable codes that clients can rely on. */
public enum ErrorCode {

  VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "The request is not valid."),
  IDEMPOTENCY_KEY_REQUIRED(HttpStatus.BAD_REQUEST, "The Idempotency-Key header is missing."),
  UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Log in to continue."),
  BAD_CREDENTIALS(HttpStatus.UNAUTHORIZED, "The email or password is wrong."),
  PASSKEY_REJECTED(HttpStatus.UNAUTHORIZED, "The passkey was not accepted. Use your password."),
  FORBIDDEN(HttpStatus.FORBIDDEN, "You are not allowed to do this."),
  REAUTHENTICATION_FAILED(HttpStatus.FORBIDDEN, "The password is wrong."),
  ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, "There is no such account."),
  TRANSACTION_NOT_FOUND(HttpStatus.NOT_FOUND, "There is no such transaction."),
  ACCOUNT_NOT_ACTIVE(HttpStatus.CONFLICT, "Only active accounts can send or receive money."),
  ACCOUNT_NOT_EMPTY(HttpStatus.CONFLICT, "Only an account with a zero balance can be closed."),
  INVALID_STATUS_CHANGE(HttpStatus.CONFLICT, "The account cannot change to this status."),
  EMAIL_TAKEN(HttpStatus.CONFLICT, "An account with this email already exists."),
  CURRENCY_MISMATCH(HttpStatus.UNPROCESSABLE_CONTENT, "The currencies do not match."),
  INSUFFICIENT_FUNDS(HttpStatus.UNPROCESSABLE_CONTENT, "There is not enough money."),
  SAME_ACCOUNT(HttpStatus.UNPROCESSABLE_CONTENT, "Choose two different accounts."),
  IDEMPOTENCY_KEY_REUSED(HttpStatus.UNPROCESSABLE_CONTENT,
      "This Idempotency-Key was already used for a different request."),
  VERIFICATION_LOCKED(HttpStatus.TOO_MANY_REQUESTS,
      "Too many wrong passwords. Try again in 15 minutes."),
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
