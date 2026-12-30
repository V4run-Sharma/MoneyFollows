package io.github.v4runsharma.transactions.internal;

import static io.github.v4runsharma.Parallel.together;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.v4runsharma.TestcontainersConfiguration;
import io.github.v4runsharma.shared.CurrentUser;
import io.github.v4runsharma.shared.DomainException;
import io.github.v4runsharma.shared.Money;
import io.github.v4runsharma.shared.Role;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Calls the service directly. Over HTTP the slow password check would spread the requests out,
 * and they would hardly ever meet at the row locks.
 *
 * <p>Repeated, because a race that is lost one time in ten would pass a single run.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ConcurrencyIT {

  private static final int RUNS = 20;
  private static final int THREADS = 20;

  record Account(UUID id, String number) {}

  @Autowired
  MoneyMovementService movements;

  @Autowired
  JdbcTemplate jdbc;

  private final UUID customerId = UUID.randomUUID();
  private final CurrentUser asha = new CurrentUser(UUID.randomUUID(), Role.CUSTOMER, customerId);
  private final CurrentUser admin = new CurrentUser(UUID.randomUUID(), Role.ADMIN, null);

  @BeforeEach
  void addUsers() {
    String email = customerId + "@example.test";
    jdbc.update("INSERT INTO customers VALUES (?, 'Asha', ?, now())", customerId, email);
    for (CurrentUser user : new CurrentUser[] {asha, admin}) {
      jdbc.update("""
          INSERT INTO users (id, email, password_hash, role, customer_id, created_at)
          VALUES (?, ?, 'unused', ?, ?, now())
          """, user.userId(), user.role().name().toLowerCase() + email, user.role().name(),
          user.customerId());
    }
  }

  @RepeatedTest(RUNS)
  void parallelTransfersCannotOverdraw() throws Exception {
    Account from = account("100");
    Account to = account("0");
    var results = together(THREADS, _ -> outcome(() -> transfer(from, to, "10", newKey())));
    assertThat(results).filteredOn("moved"::equals).hasSize(10);
    assertThat(results).filteredOn("INSUFFICIENT_FUNDS"::equals).hasSize(10);
    assertThat(balance(from)).isZero();
    assertThat(balance(to)).isEqualByComparingTo("100");
  }

  @RepeatedTest(RUNS)
  void parallelWithdrawalsCannotOverdraw() throws Exception {
    Account account = account("100");
    var results = together(THREADS, _ -> outcome(() -> movements.withdraw(
        new CashCommand(account.id(), rupees("10"), null), admin, newKey())));
    assertThat(results).filteredOn("moved"::equals).hasSize(10);
    assertThat(results).filteredOn("INSUFFICIENT_FUNDS"::equals).hasSize(10);
    assertThat(balance(account)).isZero();
  }

  @RepeatedTest(RUNS)
  void oppositeTransfersDoNotDeadlock() throws Exception {
    Account a = account("1000");
    Account b = account("1000");
    var results = together(THREADS, i -> outcome(() -> i % 2 == 0
        ? transfer(a, b, "7", newKey())
        : transfer(b, a, "3", newKey())));
    assertThat(results).containsOnly("moved");
    assertThat(balance(a)).isEqualByComparingTo("960");
    assertThat(balance(b)).isEqualByComparingTo("1040");
  }

  @RepeatedTest(RUNS)
  void parallelRepeatsMoveTheMoneyOnce() throws Exception {
    Account from = account("100");
    Account to = account("0");
    String key = newKey();
    var results = together(THREADS, _ -> () -> transfer(from, to, "10", key));
    assertThat(results).extracting(MovementResult::transactionId).containsOnly(
        results.getFirst().transactionId());
    assertThat(results).filteredOn(r -> !r.replayed()).hasSize(1);
    assertThat(balance(from)).isEqualByComparingTo("90");
  }

  private MovementResult transfer(Account from, Account to, String amount, String key) {
    return movements.transfer(new TransferCommand(from.id(), to.number(), rupees(amount), null),
        asha, key);
  }

  private static Callable<String> outcome(Callable<MovementResult> movement) {
    return () -> {
      try {
        movement.call();
        return "moved";
      } catch (DomainException ex) {
        return ex.code().name();
      }
    };
  }

  private Account account(String amount) {
    Account account = new Account(UUID.randomUUID(), jdbc.queryForObject(
        "SELECT nextval('account_number_seq') || '0'", String.class));
    jdbc.update("""
        INSERT INTO accounts (id, customer_id, account_number, type, currency, status, created_at)
        VALUES (?, ?, ?, 'SAVINGS', 'INR', 'ACTIVE', now())
        """, account.id(), customerId, account.number());
    if (!amount.equals("0")) {
      movements.deposit(new CashCommand(account.id(), rupees(amount), null), admin, newKey());
    }
    return account;
  }

  private BigDecimal balance(Account account) {
    return jdbc.queryForObject("SELECT balance FROM accounts WHERE id = ?", BigDecimal.class,
        account.id());
  }

  private static Money rupees(String amount) {
    return new Money(new BigDecimal(amount), Money.INR);
  }

  private static String newKey() {
    return UUID.randomUUID().toString();
  }

}
