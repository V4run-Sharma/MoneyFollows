package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.shared.Money;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

record TransferCommand(UUID fromAccountId, String toAccountNumber, Money amount,
    @Nullable String description) {

  String hash() {
    return RequestHash.of(Operation.TRANSFER, fromAccountId.toString(), toAccountNumber,
        amount.amount().toPlainString(), description);
  }

}
