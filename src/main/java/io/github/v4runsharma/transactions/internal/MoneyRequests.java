package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import io.github.v4runsharma.shared.Money;
import java.math.BigDecimal;
import java.net.URI;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;

/** What the requests that move money have in common. */
final class MoneyRequests {

  static final String IDEMPOTENCY_KEY = "Idempotency-Key";

  /** Up to 12 digits and two decimals, with at least one digit above zero. */
  static final String AMOUNT = "(?=.*[1-9])\\d{1,12}(\\.\\d{1,2})?";

  /** Postgres cannot store the NUL character. */
  static final String DESCRIPTION = "[^\\x00]*";

  private static final Pattern KEY = Pattern.compile("[A-Za-z0-9-]{8,64}");

  private MoneyRequests() {}

  static String requireKey(@Nullable String key) {
    if (key == null || key.isBlank()) {
      throw new DomainException(ErrorCode.IDEMPOTENCY_KEY_REQUIRED);
    }
    if (!KEY.matcher(key).matches()) {
      throw new DomainException(ErrorCode.VALIDATION_FAILED);
    }
    return key;
  }

  static Money rupees(String amount) {
    return new Money(new BigDecimal(amount), Money.INR);
  }

  static @Nullable String clean(@Nullable String description) {
    return description == null || description.isBlank() ? null : description.strip();
  }

  /** A repeat gets the same status and body as the original, plus a header that says so. */
  static ResponseEntity<TransactionResponse> respond(MovementResult result,
      TransactionResponse transaction) {
    ResponseEntity.BodyBuilder response =
        ResponseEntity.created(URI.create("/api/v1/transactions/" + transaction.id()));
    if (result.replayed()) {
      response.header("Idempotency-Replayed", "true");
    }
    return response.body(transaction);
  }

}
