package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.shared.Money;
import io.github.v4runsharma.transactions.TransactionType;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

record PostingCommand(TransactionType type, Money amount, @Nullable String description,
    UUID initiatedBy, List<PostingLine> lines) {

  List<UUID> accountIds() {
    return lines.stream().map(PostingLine::accountId).toList();
  }

}
