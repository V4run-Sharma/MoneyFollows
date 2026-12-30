package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.shared.Money;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A deposit or a withdrawal. */
record CashCommand(UUID accountId, Money amount, @Nullable String description) {

  String hash(Operation operation) {
    return RequestHash.of(operation, accountId.toString(), "", amount.amount().toPlainString(),
        description);
  }

}
