package io.github.v4runsharma;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.v4runsharma.transactions.TransactionPosted;
import java.math.BigDecimal;
import java.util.UUID;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Runs the whole application against Postgres and calls it over HTTP. Tests share one database,
 * so each creates its own customers.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "moneyfollows.admin.email=admin@example.test",
    "moneyfollows.admin.password=test-admin-password"})
@Import({TestcontainersConfiguration.class, ApiTest.FailingListener.class})
abstract class ApiTest {

  static final String PASSWORD = "test-customer-password";

  /** Moving exactly this much fails, after the balances and the transaction are written. */
  static final String FAILING_AMOUNT = "666.66";

  @TestConfiguration(proxyBeanMethods = false)
  static class FailingListener {

    @EventListener
    void fail(TransactionPosted event) {
      if (event.amount().amount().equals(new BigDecimal(FAILING_AMOUNT))) {
        throw new IllegalStateException("Failure forced by a test");
      }
    }

  }

  record Account(String id, String number) {}

  @LocalServerPort
  int port;

  @Autowired
  JdbcTemplate jdbc;

  TestBrowser customer() throws Exception {
    return customer("Asha", UUID.randomUUID() + "@example.test");
  }

  TestBrowser customer(String fullName, String email) throws Exception {
    TestBrowser browser = new TestBrowser(port).ready();
    assertThat(browser.register(fullName, email, PASSWORD).status()).isEqualTo(201);
    assertThat(browser.login(email, PASSWORD).status()).isEqualTo(204);
    return browser.ready();
  }

  TestBrowser admin() throws Exception {
    TestBrowser browser = new TestBrowser(port).ready();
    assertThat(browser.login("admin@example.test", "test-admin-password").status())
        .isEqualTo(204);
    return browser.ready();
  }

  static TestBrowser.Reply open(TestBrowser browser, String type) throws Exception {
    return browser.json("POST", "/api/v1/accounts", "{\"type\":\"" + type + "\"}");
  }

  static TestBrowser.Reply setStatus(TestBrowser browser, String id, String status)
      throws Exception {
    return browser.json("PATCH", "/api/v1/accounts/" + id + "/status",
        "{\"status\":\"" + status + "\"}");
  }

  /** Opens an account and deposits into it, unless the amount is zero. */
  Account account(TestBrowser owner, String amount) throws Exception {
    JSONObject opened = open(owner, "SAVINGS").body();
    Account account = new Account(opened.getString("id"), opened.getString("accountNumber"));
    if (new BigDecimal(amount).signum() > 0) {
      assertThat(deposit(admin(), account.id(), amount).status()).isEqualTo(201);
    }
    return account;
  }

  static String newKey() {
    return UUID.randomUUID().toString();
  }

  static TestBrowser.Reply deposit(TestBrowser admin, String accountId, String amount)
      throws Exception {
    return cash(admin, "deposits", accountId, amount, newKey());
  }

  static TestBrowser.Reply withdraw(TestBrowser admin, String accountId, String amount)
      throws Exception {
    return cash(admin, "withdrawals", accountId, amount, newKey());
  }

  static TestBrowser.Reply cash(TestBrowser admin, String kind, String accountId, String amount,
      String key) throws Exception {
    return admin.json("POST", "/api/v1/accounts/" + accountId + "/" + kind,
        new JSONObject().put("amount", amount).toString(), "Idempotency-Key", key);
  }

  static TestBrowser.Reply transfer(TestBrowser owner, Account from, Account to, String amount)
      throws Exception {
    return transfer(owner, transferBody(from, to, amount), newKey());
  }

  static TestBrowser.Reply transfer(TestBrowser owner, JSONObject body, String key)
      throws Exception {
    return owner.json("POST", "/api/v1/transfers", body.toString(), "Idempotency-Key", key);
  }

  static JSONObject transferBody(Account from, Account to, String amount) {
    return new JSONObject()
        .put("fromAccountId", from.id())
        .put("toAccountNumber", to.number())
        .put("amount", amount)
        .put("password", PASSWORD);
  }

  BigDecimal balance(Account account) {
    return jdbc.queryForObject("SELECT balance FROM accounts WHERE id = ?::uuid",
        BigDecimal.class, account.id());
  }

  int entryCount(Account account) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM transaction_entries WHERE account_id = ?::uuid",
        Integer.class, account.id());
  }

  /** The query from the ERD. It covers every account, including those of other tests. */
  void assertEntriesExplainEveryBalance() {
    assertThat(jdbc.queryForList("""
        SELECT a.id, a.balance, COALESCE(e.total, 0) AS entries_total
        FROM accounts a
        LEFT JOIN (
          SELECT account_id,
                 SUM(CASE direction WHEN 'CREDIT' THEN amount ELSE -amount END) AS total
          FROM transaction_entries
          GROUP BY account_id
        ) e ON e.account_id = a.id
        WHERE a.balance <> COALESCE(e.total, 0)
        """)).isEmpty();
  }

}
