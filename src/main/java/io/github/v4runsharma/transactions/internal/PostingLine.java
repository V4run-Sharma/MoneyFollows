package io.github.v4runsharma.transactions.internal;

import java.util.UUID;

record PostingLine(UUID accountId, Direction direction) {

  static PostingLine debit(UUID accountId) {
    return new PostingLine(accountId, Direction.DEBIT);
  }

  static PostingLine credit(UUID accountId) {
    return new PostingLine(accountId, Direction.CREDIT);
  }

}
