package io.github.v4runsharma;

import static io.github.v4runsharma.Parallel.together;
import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.sql.DataSource;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class IdempotencyIT extends ApiTest {

  @Autowired
  DataSource dataSource;

  @Test
  void aRepeatReturnsTheOriginalAndMovesNothing() throws Exception {
    TestBrowser asha = customer();
    Account from = account(asha, "100");
    Account to = account(asha, "0");
    String key = newKey();

    var first = transfer(asha, transferBody(from, to, "30"), key);
    // The same amount written differently is the same request
    var second = transfer(asha, transferBody(from, to, "30.00"), key);
    assertThat(second.status()).isEqualTo(first.status()).isEqualTo(201);
    assertThat(second.raw()).isEqualTo(first.raw());
    assertThat(second.headers().firstValue("Idempotency-Replayed")).hasValue("true");
    assertThat(balance(from)).isEqualByComparingTo("70");

    TestBrowser admin = admin();
    String cashKey = newKey();
    var deposit = cash(admin, "deposits", from.id(), "5", cashKey);
    assertThat(cash(admin, "deposits", from.id(), "5", cashKey).raw()).isEqualTo(deposit.raw());
    assertThat(balance(from)).isEqualByComparingTo("75");
  }

  @Test
  void aKeyCannotBeReusedForADifferentRequest() throws Exception {
    TestBrowser asha = customer();
    Account from = account(asha, "100");
    Account to = account(asha, "0");
    String key = newKey();
    transfer(asha, transferBody(from, to, "30"), key);

    for (JSONObject changed : new JSONObject[] {
        transferBody(from, to, "31"),
        transferBody(to, from, "30"),
        transferBody(from, to, "30").put("description", "Rent")}) {
      var reply = transfer(asha, changed, key);
      assertThat(reply.status()).isEqualTo(422);
      assertThat(reply.code()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
    }
    TestBrowser admin = admin();
    String cashKey = newKey();
    cash(admin, "deposits", from.id(), "1", cashKey);
    assertThat(cash(admin, "withdrawals", from.id(), "1", cashKey).code())
        .isEqualTo("IDEMPOTENCY_KEY_REUSED");
    assertThat(balance(from)).isEqualByComparingTo("71");
  }

  @Test
  void customersDoNotShareKeys() throws Exception {
    String key = newKey();
    for (int i = 0; i < 2; i++) {
      TestBrowser customer = customer();
      Account from = account(customer, "10");
      var sent = transfer(customer, transferBody(from, account(customer, "0"), "10"), key);
      assertThat(sent.status()).isEqualTo(201);
      assertThat(sent.headers().firstValue("Idempotency-Replayed")).isEmpty();
    }
  }

  @Test
  void aFailedRequestGivesItsKeyBack() throws Exception {
    TestBrowser asha = customer();
    Account from = account(asha, "10");
    Account to = account(asha, "0");
    String key = newKey();
    assertThat(transfer(asha, transferBody(from, to, "20"), key).code())
        .isEqualTo("INSUFFICIENT_FUNDS");

    deposit(admin(), from.id(), "10");
    assertThat(transfer(asha, transferBody(from, to, "20"), key).status()).isEqualTo(201);
    assertThat(balance(to)).isEqualByComparingTo("20");
  }

  @Test
  void aFailureAfterTheBalancesChangeRollsEverythingBack() throws Exception {
    TestBrowser asha = customer();
    Account from = account(asha, "1000");
    Account to = account(asha, "0");
    String key = newKey();

    assertThat(transfer(asha, transferBody(from, to, FAILING_AMOUNT), key).status())
        .isEqualTo(500);
    assertThat(balance(from)).isEqualByComparingTo("1000");
    assertThat(balance(to)).isZero();
    assertThat(entryCount(from)).isOne();
    assertThat(entryCount(to)).isZero();
    assertThat(jdbc.queryForObject(
        "SELECT count(*) FROM idempotency_keys WHERE idempotency_key = ?", Integer.class, key))
        .isZero();
  }

  @Test
  void parallelRepeatsMoveTheMoneyOnce() throws Exception {
    TestBrowser asha = customer();
    Account from = account(asha, "100");
    Account to = account(asha, "0");
    String key = newKey();

    List<TestBrowser.Reply> replies =
        together(10, _ -> () -> transfer(asha, transferBody(from, to, "10"), key));
    Set<String> bodies = new HashSet<>();
    for (TestBrowser.Reply reply : replies) {
      assertThat(reply.status()).isEqualTo(201);
      bodies.add(reply.raw());
    }
    assertThat(bodies).hasSize(1);
    assertThat(replies.stream()
        .filter(r -> r.headers().firstValue("Idempotency-Replayed").isEmpty())).hasSize(1);
    assertThat(balance(from)).isEqualByComparingTo("90");
    assertThat(balance(to)).isEqualByComparingTo("10");
  }

  /** Covers both waits: for a locked account, and for the first request with the same key. */
  @Test
  void givesUpWaitingAfterFiveSecondsAndCanBeRetried() throws Exception {
    Account account = account(customer(), "0");
    TestBrowser admin = admin();
    String key = newKey();

    try (Connection blocker = dataSource.getConnection()) {
      blocker.setAutoCommit(false);
      try (var statement = blocker.prepareStatement(
          "SELECT 1 FROM accounts WHERE id = ?::uuid FOR UPDATE")) {
        statement.setString(1, account.id());
        statement.execute();
      }
      var replies =
          together(2, _ -> () -> cash(admin, "deposits", account.id(), "10", key));
      assertThat(replies).allSatisfy(reply -> {
        assertThat(reply.status()).isEqualTo(503);
        assertThat(reply.code()).isEqualTo("BUSY");
        assertThat(reply.headers().firstValue("Retry-After")).hasValue("1");
      });
      blocker.rollback();
      blocker.setAutoCommit(true);
    }
    assertThat(cash(admin, "deposits", account.id(), "10", key).status()).isEqualTo(201);
    assertThat(balance(account)).isEqualByComparingTo("10");
  }

}
