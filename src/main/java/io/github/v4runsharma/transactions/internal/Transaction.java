package io.github.v4runsharma.transactions.internal;

import io.github.v4runsharma.shared.Money;
import io.github.v4runsharma.transactions.TransactionType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.UuidGenerator;
import org.jspecify.annotations.Nullable;

/** Never changed once written. A mistake is fixed with a new transaction. */
@Entity
@Immutable
@Table(name = "transactions")
class Transaction {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @Enumerated(EnumType.STRING)
  private TransactionType type;

  private BigDecimal amount;
  private String currency;
  private String description;
  private UUID initiatedBy;
  private Instant createdAt;

  @OneToMany(mappedBy = "transaction", cascade = CascadeType.PERSIST)
  @OrderBy("id")
  private List<TransactionEntry> entries = new ArrayList<>();

  protected Transaction() {}

  private Transaction(PostingCommand command, Instant createdAt) {
    this.type = command.type();
    this.amount = command.amount().amount();
    this.currency = command.amount().currency().getCurrencyCode();
    this.description = command.description();
    this.initiatedBy = command.initiatedBy();
    this.createdAt = createdAt;
  }

  static Transaction of(PostingCommand command, Instant createdAt) {
    return new Transaction(command, createdAt);
  }

  void addEntry(PostingLine line, Money amount, Money balanceAfter) {
    entries.add(new TransactionEntry(this, line, amount, balanceAfter, createdAt));
  }

  UUID id() {
    return id;
  }

  TransactionType type() {
    return type;
  }

  Money amount() {
    return money(amount);
  }

  @Nullable String description() {
    return description;
  }

  Instant createdAt() {
    return createdAt;
  }

  List<TransactionEntry> entries() {
    return entries;
  }

  /** The database keeps four decimals, which is more than a currency may allow. */
  Money money(BigDecimal value) {
    return new Money(value.stripTrailingZeros(), Currency.getInstance(currency));
  }

}
