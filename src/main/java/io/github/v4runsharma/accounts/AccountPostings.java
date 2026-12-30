package io.github.v4runsharma.accounts;

import io.github.v4runsharma.shared.Money;
import java.util.Collection;
import java.util.UUID;

/** For PostingService only. Every method needs a transaction that is already open. */
public interface AccountPostings {

  /** Call this before debit or credit. Throws ACCOUNT_NOT_FOUND if any account is missing. */
  void lock(Collection<UUID> accountIds);

  /** Returns the new balance. */
  Money debit(UUID accountId, Money amount);

  /** Returns the new balance. */
  Money credit(UUID accountId, Money amount);

}
