package io.github.v4runsharma.accounts.internal;

import java.time.Instant;
import java.util.UUID;

/** The balance is a string, so that no client reads it as a floating point number. */
record AccountResponse(UUID id, String accountNumber, AccountType type, String currency,
    String balance, AccountStatus status, Instant createdAt) {

  static AccountResponse of(Account account) {
    return new AccountResponse(account.id(), account.accountNumber(), account.type(),
        account.currency(), account.balance().amount().toPlainString(), account.status(),
        account.createdAt());
  }

}
