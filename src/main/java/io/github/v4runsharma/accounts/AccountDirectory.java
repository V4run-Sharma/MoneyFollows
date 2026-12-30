package io.github.v4runsharma.accounts;

import io.github.v4runsharma.shared.CurrentUser;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Finds accounts and checks who owns them, for other modules. Never returns a balance. */
public interface AccountDirectory {

  /** Throws ACCOUNT_NOT_FOUND unless the user is an admin or owns the account. */
  void requireReadable(UUID accountId, CurrentUser user);

  /** Throws ACCOUNT_NOT_FOUND unless the customer owns the account. */
  void requireOwned(UUID accountId, UUID customerId);

  /** Throws ACCOUNT_NOT_FOUND if there is no such number. */
  UUID idOf(String accountNumber);

  Map<UUID, String> numbersOf(Collection<UUID> accountIds);

  Set<UUID> ownedAmong(Collection<UUID> accountIds, UUID customerId);

}
