package io.github.v4runsharma.accounts.internal;

import io.github.v4runsharma.shared.CurrentUser;
import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import io.github.v4runsharma.shared.Role;
import java.time.Clock;
import java.util.Currency;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ownership is checked here, so every caller gets it. */
@Service
@Transactional(readOnly = true)
class AccountService {

  private static final Currency INR = Currency.getInstance("INR");

  private final AccountRepository accounts;
  private final AccountNumberGenerator numbers;
  private final Clock clock;

  AccountService(AccountRepository accounts, AccountNumberGenerator numbers, Clock clock) {
    this.accounts = accounts;
    this.numbers = numbers;
    this.clock = clock;
  }

  @Transactional
  AccountResponse open(AccountType type, CurrentUser user) {
    UUID customerId = Objects.requireNonNull(user.customerId(), "Only customers have accounts");
    Account account = new Account(customerId, numbers.next(), type, INR, clock.instant());
    return AccountResponse.of(accounts.save(account));
  }

  /** Customers get their own accounts. Admins look one up by number; there is no full list. */
  List<AccountResponse> list(@Nullable String accountNumber, CurrentUser user) {
    if (user.role() == Role.ADMIN) {
      if (accountNumber == null || accountNumber.isBlank()) {
        throw new DomainException(ErrorCode.VALIDATION_FAILED);
      }
      return accounts.findByAccountNumber(accountNumber).stream()
          .map(AccountResponse::of)
          .toList();
    }
    return accounts.findByCustomerIdOrderById(user.customerId()).stream()
        .filter(a -> accountNumber == null || a.accountNumber().equals(accountNumber))
        .map(AccountResponse::of)
        .toList();
  }

  /** Someone else's account is reported as missing, so that its existence is not revealed. */
  AccountResponse get(UUID accountId, CurrentUser user) {
    return accounts.findById(accountId)
        .filter(a -> user.role() == Role.ADMIN || a.customerId().equals(user.customerId()))
        .map(AccountResponse::of)
        .orElseThrow(() -> new DomainException(ErrorCode.ACCOUNT_NOT_FOUND));
  }

  /** Locks the row, so that an account cannot be closed while money is moving. */
  @Transactional
  AccountResponse changeStatus(UUID accountId, AccountStatus status, CurrentUser user) {
    if (user.role() != Role.ADMIN) {
      throw new DomainException(ErrorCode.FORBIDDEN);
    }
    Account account = accounts.findAndLock(accountId)
        .orElseThrow(() -> new DomainException(ErrorCode.ACCOUNT_NOT_FOUND));
    account.changeStatus(status);
    return AccountResponse.of(account);
  }

}
