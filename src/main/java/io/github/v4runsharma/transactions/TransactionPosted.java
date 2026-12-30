package io.github.v4runsharma.transactions;

import io.github.v4runsharma.shared.Money;
import java.util.UUID;

/** Published inside the transaction that moves the money. Nothing listens until Stage 2. */
public record TransactionPosted(UUID transactionId, TransactionType type, Money amount) {}
