package io.github.v4runsharma.transactions.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface TransactionEntryRepository
    extends JpaRepository<TransactionEntry, Long>, JpaSpecificationExecutor<TransactionEntry> {}
