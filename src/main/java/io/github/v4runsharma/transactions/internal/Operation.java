package io.github.v4runsharma.transactions.internal;

/** What an idempotency key was used for. */
enum Operation {
  DEPOSIT,
  WITHDRAWAL,
  TRANSFER
}
