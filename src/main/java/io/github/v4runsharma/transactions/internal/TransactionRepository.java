package io.github.v4runsharma.transactions.internal;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface TransactionRepository extends JpaRepository<Transaction, UUID> {

  @Query("select t from Transaction t join fetch t.entries where t.id = :id")
  Optional<Transaction> findWithEntries(UUID id);

}
