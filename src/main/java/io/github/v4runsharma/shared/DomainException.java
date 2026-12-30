package io.github.v4runsharma.shared;

import java.time.Duration;
import org.jspecify.annotations.Nullable;

/** A business rule was broken. Turned into an error response by {@link ApiExceptionHandler}. */
public class DomainException extends RuntimeException {

  private final ErrorCode code;
  private final @Nullable Duration retryAfter;

  public DomainException(ErrorCode code) {
    this(code, null);
  }

  /** @param retryAfter how long the client should wait, sent as {@code Retry-After} */
  public DomainException(ErrorCode code, @Nullable Duration retryAfter) {
    super(code.message());
    this.code = code;
    this.retryAfter = retryAfter;
  }

  public ErrorCode code() {
    return code;
  }

  public @Nullable Duration retryAfter() {
    return retryAfter;
  }

}
