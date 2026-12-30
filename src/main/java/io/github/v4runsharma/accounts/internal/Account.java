package io.github.v4runsharma.accounts.internal;

import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import io.github.v4runsharma.shared.Money;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "accounts")
class Account {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  private UUID customerId;
  private String accountNumber;

  @Enumerated(EnumType.STRING)
  private AccountType type;

  private String currency;
  private BigDecimal balance;

  @Enumerated(EnumType.STRING)
  private AccountStatus status;

  @Version
  private long version;

  private Instant createdAt;

  protected Account() {}

  Account(UUID customerId, String accountNumber, AccountType type, Currency currency,
      Instant createdAt) {
    this.customerId = customerId;
    this.accountNumber = accountNumber;
    this.type = type;
    this.currency = currency.getCurrencyCode();
    this.balance = BigDecimal.ZERO;
    this.status = AccountStatus.ACTIVE;
    this.createdAt = createdAt;
  }

  /** @return the new balance */
  Money debit(Money amount) {
    requireActive();
    if (balance().isLessThan(amount)) {
      throw new DomainException(ErrorCode.INSUFFICIENT_FUNDS);
    }
    balance = balance().minus(amount).amount();
    return balance();
  }

  /** @return the new balance */
  Money credit(Money amount) {
    requireActive();
    balance = balance().plus(amount).amount();
    return balance();
  }

  void changeStatus(AccountStatus next) {
    if (!status.canBecome(next)) {
      throw new DomainException(ErrorCode.INVALID_STATUS_CHANGE);
    }
    if (next == AccountStatus.CLOSED && balance.signum() != 0) {
      throw new DomainException(ErrorCode.ACCOUNT_NOT_EMPTY);
    }
    status = next;
  }

  private void requireActive() {
    if (status != AccountStatus.ACTIVE) {
      throw new DomainException(ErrorCode.ACCOUNT_NOT_ACTIVE);
    }
  }

  Money balance() {
    return new Money(balance.stripTrailingZeros(), Currency.getInstance(currency));
  }

  UUID id() {
    return id;
  }

  UUID customerId() {
    return customerId;
  }

  String accountNumber() {
    return accountNumber;
  }

  AccountType type() {
    return type;
  }

  String currency() {
    return currency;
  }

  AccountStatus status() {
    return status;
  }

  Instant createdAt() {
    return createdAt;
  }

}
