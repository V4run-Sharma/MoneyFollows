package io.github.v4runsharma.accounts.internal;

import io.github.v4runsharma.accounts.AccountDirectory;
import io.github.v4runsharma.accounts.AccountPostings;
import io.github.v4runsharma.shared.CurrentUser;
import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import io.github.v4runsharma.shared.Money;
import io.github.v4runsharma.shared.Role;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Ownership is checked here, so every caller gets it. */
@Service
@Transactional(readOnly = true)
class AccountService implements AccountDirectory, AccountPostings {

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
    Account account = new Account(customerId, numbers.next(), type, Money.INR, clock.instant());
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

  @Override
  public void requireReadable(UUID accountId, CurrentUser user) {
    UUID owner = accounts.findCustomerId(accountId)
        .orElseThrow(() -> new DomainException(ErrorCode.ACCOUNT_NOT_FOUND));
    if (user.role() != Role.ADMIN && !owner.equals(user.customerId())) {
      throw new DomainException(ErrorCode.ACCOUNT_NOT_FOUND);
    }
  }

  @Override
  public void requireOwned(UUID accountId, UUID customerId) {
    accounts.findCustomerId(accountId)
        .filter(owner -> owner.equals(customerId))
        .orElseThrow(() -> new DomainException(ErrorCode.ACCOUNT_NOT_FOUND));
  }

  @Override
  public UUID idOf(String accountNumber) {
    return accounts.findIdByAccountNumber(accountNumber)
        .orElseThrow(() -> new DomainException(ErrorCode.ACCOUNT_NOT_FOUND));
  }

  @Override
  public Map<UUID, String> numbersOf(Collection<UUID> accountIds) {
    return accounts.findNumbers(accountIds).stream().collect(Collectors.toMap(
        AccountRepository.NumberedAccount::getId,
        AccountRepository.NumberedAccount::getAccountNumber));
  }

  @Override
  public Set<UUID> ownedAmong(Collection<UUID> accountIds, UUID customerId) {
    return accounts.findOwned(accountIds, customerId);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void lock(Collection<UUID> accountIds) {
    if (accounts.lockAll(accountIds).size() != Set.copyOf(accountIds).size()) {
      throw new DomainException(ErrorCode.ACCOUNT_NOT_FOUND);
    }
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public Money debit(UUID accountId, Money amount) {
    return accounts.findById(accountId).orElseThrow().debit(amount);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public Money credit(UUID accountId, Money amount) {
    return accounts.findById(accountId).orElseThrow().credit(amount);
  }

}
