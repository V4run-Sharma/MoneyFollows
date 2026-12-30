package io.github.v4runsharma.accounts.internal;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface AccountRepository extends JpaRepository<Account, UUID> {

  List<Account> findByCustomerIdOrderById(UUID customerId);

  Optional<Account> findByAccountNumber(String accountNumber);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from Account a where a.id = :id")
  Optional<Account> findAndLock(UUID id);

  /** Always in id order, so that two transfers between the same accounts cannot deadlock. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from Account a where a.id in :ids order by a.id")
  List<Account> lockAll(Collection<UUID> ids);

  // These read single columns, so that no unlocked Account is cached before lockAll runs

  @Query("select a.customerId from Account a where a.id = :id")
  Optional<UUID> findCustomerId(UUID id);

  @Query("select a.id from Account a where a.accountNumber = :accountNumber")
  Optional<UUID> findIdByAccountNumber(String accountNumber);

  @Query("select a.id as id, a.accountNumber as accountNumber from Account a where a.id in :ids")
  List<NumberedAccount> findNumbers(Collection<UUID> ids);

  @Query("select a.id from Account a where a.id in :ids and a.customerId = :customerId")
  Set<UUID> findOwned(Collection<UUID> ids, UUID customerId);

  interface NumberedAccount {

    UUID getId();

    String getAccountNumber();

  }

  @Query(value = "SELECT nextval('account_number_seq')", nativeQuery = true)
  long nextAccountSequence();

}
