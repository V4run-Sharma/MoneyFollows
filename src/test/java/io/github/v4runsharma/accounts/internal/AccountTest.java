package io.github.v4runsharma.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import io.github.v4runsharma.shared.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AccountTest {

  private final Account account = new Account(UUID.randomUUID(), "100000000016",
      AccountType.SAVINGS, Currency.getInstance("INR"), Instant.EPOCH);

  @Test
  void opensActiveWithAZeroBalance() {
    assertThat(account.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(account.balance().amount()).isEqualByComparingTo("0");
  }

  @Test
  void freezesAndUnfreezes() {
    account.changeStatus(AccountStatus.FROZEN);
    assertRejected(AccountStatus.CLOSED, ErrorCode.INVALID_STATUS_CHANGE);
    account.changeStatus(AccountStatus.ACTIVE);
    assertThat(account.status()).isEqualTo(AccountStatus.ACTIVE);
  }

  @Test
  void closingIsPermanent() {
    account.changeStatus(AccountStatus.CLOSED);
    for (AccountStatus next : AccountStatus.values()) {
      assertRejected(next, ErrorCode.INVALID_STATUS_CHANGE);
    }
  }

  @Test
  void cannotCloseWithMoneyInIt() {
    ReflectionTestUtils.setField(account, "balance", new BigDecimal("0.0100"));
    assertRejected(AccountStatus.CLOSED, ErrorCode.ACCOUNT_NOT_EMPTY);
  }

  @Test
  void debitsAndCreditsReturnTheNewBalance() {
    assertThat(account.credit(rupees("100"))).isEqualTo(rupees("100"));
    assertThat(account.debit(rupees("99.99"))).isEqualTo(rupees("0.01"));
    assertThat(account.debit(rupees("0.01"))).isEqualTo(rupees("0"));
  }

  @Test
  void cannotGoBelowZero() {
    account.credit(rupees("10"));
    assertRejected(() -> account.debit(rupees("10.01")), ErrorCode.INSUFFICIENT_FUNDS);
    assertThat(account.balance()).isEqualTo(rupees("10"));
  }

  @Test
  void onlyAnActiveAccountMovesMoney() {
    account.credit(rupees("10"));
    account.changeStatus(AccountStatus.FROZEN);
    assertRejected(() -> account.credit(rupees("1")), ErrorCode.ACCOUNT_NOT_ACTIVE);
    assertRejected(() -> account.debit(rupees("1")), ErrorCode.ACCOUNT_NOT_ACTIVE);
  }

  @Test
  void refusesOtherCurrencies() {
    Money dollar = new Money(BigDecimal.ONE, Currency.getInstance("USD"));
    assertRejected(() -> account.credit(dollar), ErrorCode.CURRENCY_MISMATCH);
    assertRejected(() -> account.debit(dollar), ErrorCode.CURRENCY_MISMATCH);
  }

  private static Money rupees(String amount) {
    return new Money(new BigDecimal(amount), Money.INR);
  }

  private void assertRejected(AccountStatus next, ErrorCode code) {
    assertRejected(() -> account.changeStatus(next), code);
  }

  private static void assertRejected(ThrowingCallable action, ErrorCode code) {
    assertThatThrownBy(action)
        .isInstanceOfSatisfying(DomainException.class,
            e -> assertThat(e.code()).isEqualTo(code));
  }

}
