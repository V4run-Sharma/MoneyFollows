package io.github.v4runsharma.shared;

/** A business rule was broken. Turned into an error response by {@link ApiExceptionHandler}. */
public class DomainException extends RuntimeException {

  private final ErrorCode code;

  public DomainException(ErrorCode code) {
    super(code.message());
    this.code = code;
  }

  public ErrorCode code() {
    return code;
  }

}
