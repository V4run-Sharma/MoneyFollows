package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.shared.Money;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * One account's side of a transaction. It is inserted while the account is locked, so within one
 * account a later entry always has a higher id. History pages rely on that.
 */
@Entity
@Immutable
@Table(name = "transaction_entries")
class TransactionEntry {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "transaction_id")
  private Transaction transaction;

  private UUID accountId;

  @Enumerated(EnumType.STRING)
  private Direction direction;

  private BigDecimal amount;
  private BigDecimal balanceAfter;
  private Instant createdAt;

  protected TransactionEntry() {}

  TransactionEntry(Transaction transaction, PostingLine line, Money amount, Money balanceAfter,
      Instant createdAt) {
    this.transaction = transaction;
    this.accountId = line.accountId();
    this.direction = line.direction();
    this.amount = amount.amount();
    this.balanceAfter = balanceAfter.amount();
    this.createdAt = createdAt;
  }

  Long id() {
    return id;
  }

  Transaction transaction() {
    return transaction;
  }

  UUID accountId() {
    return accountId;
  }

  Direction direction() {
    return direction;
  }

  Money amount() {
    return transaction.money(amount);
  }

  Money balanceAfter() {
    return transaction.money(balanceAfter);
  }

  Instant createdAt() {
    return createdAt;
  }

}
