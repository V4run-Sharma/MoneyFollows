package io.github.v4runsharma.transactions.internal;

import java.util.UUID;

/** {@code replayed} means that an earlier request with the same key did the work. */
record MovementResult(UUID transactionId, boolean replayed) {

  static MovementResult created(UUID transactionId) {
    return new MovementResult(transactionId, false);
  }

  static MovementResult replayed(UUID transactionId) {
    return new MovementResult(transactionId, true);
  }

}
