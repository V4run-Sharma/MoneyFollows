package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.transactions.TransactionType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Amounts are strings, so that no client reads them as floating point numbers. */
record TransactionResponse(UUID id, TransactionType type, String amount, String currency,
    @Nullable String description, Instant createdAt, List<Entry> entries) {

  /** Someone else's account number is masked, and their balance is null. */
  record Entry(String accountNumber, Direction direction, @Nullable String balanceAfter) {}

}
