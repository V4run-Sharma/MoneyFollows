package io.github.v4runsharma.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.ErrorCode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;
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

  private void assertRejected(AccountStatus next, ErrorCode code) {
    assertThatThrownBy(() -> account.changeStatus(next))
        .isInstanceOfSatisfying(DomainException.class,
            e -> assertThat(e.code()).isEqualTo(code));
  }

}
