package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.transactions.TransactionType;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Entries from {@code from}, included, up to {@code to}, not included. */
record HistoryQuery(UUID accountId, @Nullable TransactionType type, @Nullable Instant from,
    @Nullable Instant to, @Nullable String cursor, int limit) {}
