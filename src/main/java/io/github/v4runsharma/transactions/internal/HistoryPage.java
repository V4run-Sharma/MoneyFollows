package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.transactions.TransactionType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Newest first. {@code nextCursor} is null on the last page. */
record HistoryPage(List<Item> items, @Nullable String nextCursor) {

  record Item(UUID transactionId, TransactionType type, Direction direction, String amount,
      String currency, String balanceAfter, @Nullable String description, Instant createdAt) {

    static Item of(TransactionEntry entry) {
      Transaction transaction = entry.transaction();
      return new Item(transaction.id(), transaction.type(), entry.direction(),
          entry.amount().amount().toPlainString(),
          entry.amount().currency().getCurrencyCode(),
          entry.balanceAfter().amount().toPlainString(), transaction.description(),
          entry.createdAt());
    }

  }

}
