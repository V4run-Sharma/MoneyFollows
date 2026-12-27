package io.github.v4runsharma.accounts.internal;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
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

  @Query(value = "SELECT nextval('account_number_seq')", nativeQuery = true)
  long nextAccountSequence();

}
