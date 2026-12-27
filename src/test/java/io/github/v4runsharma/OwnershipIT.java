package io.github.v4runsharma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "moneyfollows.admin.email=admin@example.test",
    "moneyfollows.admin.password=test-admin-password"})
@Import(TestcontainersConfiguration.class)
class OwnershipIT {

  private static final String PASSWORD = "test-customer-password";

  @LocalServerPort
  int port;

  @Autowired
  JdbcTemplate jdbc;

  @Test
  void aCustomerOpensListsAndViewsAccounts() throws Exception {
    TestBrowser asha = customer();
    var opened = open(asha, "SAVINGS");
    assertThat(opened.status()).isEqualTo(201);
    JSONObject account = opened.body();
    assertThat(account.getString("accountNumber")).matches("\\d{12}");
    assertThat(account.getString("type")).isEqualTo("SAVINGS");
    assertThat(account.getString("currency")).isEqualTo("INR");
    assertThat(account.get("balance")).isEqualTo("0.00");
    assertThat(account.getString("status")).isEqualTo("ACTIVE");
    String second = open(asha, "CHECKING").body().getString("accountNumber");

    JSONArray list = new JSONArray(asha.get("/api/v1/accounts").raw());
    assertThat(list.length()).isEqualTo(2);
    assertThat(list.getJSONObject(1).getString("accountNumber"))
        .isEqualTo(second).isNotEqualTo(account.getString("accountNumber"));
    assertThat(asha.get("/api/v1/accounts/" + account.getString("id")).status()).isEqualTo(200);
  }

  @Test
  void anotherCustomersAccountLooksMissing() throws Exception {
    JSONObject account = open(customer(), "SAVINGS").body();
    TestBrowser other = customer();

    var theirs = other.get("/api/v1/accounts/" + account.getString("id"));
    var missing = other.get("/api/v1/accounts/" + UUID.randomUUID());
    assertThat(theirs.status()).isEqualTo(404);
    assertThat(theirs.code()).isEqualTo("ACCOUNT_NOT_FOUND");
    assertThat(missing.status()).isEqualTo(404);
    assertThat(theirs.body().getString("detail")).isEqualTo(missing.body().getString("detail"));
    assertThat(other.get("/api/v1/accounts").raw()).isEqualTo("[]");
    assertThat(other.get("/api/v1/accounts?accountNumber=" + account.getString("accountNumber"))
        .raw()).isEqualTo("[]");
  }

  @Test
  void onlyAdminsChangeStatusAndOnlyCustomersOpen() throws Exception {
    TestBrowser owner = customer();
    String id = open(owner, "SAVINGS").body().getString("id");
    TestBrowser admin = admin();

    assertThat(setStatus(owner, id, "FROZEN").status()).isEqualTo(403);
    assertThat(open(admin, "SAVINGS").status()).isEqualTo(403);
    assertThat(setStatus(admin, id, "FROZEN").body().getString("status")).isEqualTo("FROZEN");
    var close = setStatus(admin, id, "CLOSED");
    assertThat(close.status()).isEqualTo(409);
    assertThat(close.code()).isEqualTo("INVALID_STATUS_CHANGE");
    assertThat(setStatus(admin, id, "ACTIVE").status()).isEqualTo(200);
    assertThat(setStatus(admin, id, "CLOSED").body().getString("status")).isEqualTo("CLOSED");
    assertThat(setStatus(admin, UUID.randomUUID().toString(), "FROZEN").status()).isEqualTo(404);
  }

  @Test
  void anAdminLooksAccountsUpByNumberAndCannotCloseAFundedOne() throws Exception {
    JSONObject account = open(customer(), "CHECKING").body();
    TestBrowser admin = admin();

    var found = admin.get("/api/v1/accounts?accountNumber=" + account.getString("accountNumber"));
    assertThat(new JSONArray(found.raw()).getJSONObject(0).getString("id"))
        .isEqualTo(account.getString("id"));
    assertThat(admin.get("/api/v1/accounts").status()).isEqualTo(400);

    jdbc.update("UPDATE accounts SET balance = 0.01 WHERE id = ?::uuid", account.getString("id"));
    var close = setStatus(admin, account.getString("id"), "CLOSED");
    assertThat(close.status()).isEqualTo(409);
    assertThat(close.code()).isEqualTo("ACCOUNT_NOT_EMPTY");
  }

  @Test
  void rejectsBadInput() throws Exception {
    TestBrowser browser = customer();
    for (String body : new String[] {"{}", "{\"type\":\"GOLD\"}"}) {
      var reply = browser.json("POST", "/api/v1/accounts", body);
      assertThat(reply.status()).isEqualTo(400);
      assertThat(reply.code()).isEqualTo("VALIDATION_FAILED");
    }
    assertThat(browser.get("/api/v1/accounts/not-a-uuid").status()).isEqualTo(400);
  }

  private TestBrowser customer() throws Exception {
    String email = UUID.randomUUID() + "@example.test";
    TestBrowser browser = new TestBrowser(port).ready();
    assertThat(browser.register("Asha", email, PASSWORD).status()).isEqualTo(201);
    assertThat(browser.login(email, PASSWORD).status()).isEqualTo(204);
    return browser.ready();
  }

  private TestBrowser admin() throws Exception {
    TestBrowser browser = new TestBrowser(port).ready();
    assertThat(browser.login("admin@example.test", "test-admin-password").status())
        .isEqualTo(204);
    return browser.ready();
  }

  private static TestBrowser.Reply open(TestBrowser browser, String type) throws Exception {
    return browser.json("POST", "/api/v1/accounts", "{\"type\":\"" + type + "\"}");
  }

  private static TestBrowser.Reply setStatus(TestBrowser browser, String id, String status)
      throws Exception {
    return browser.json("PATCH", "/api/v1/accounts/" + id + "/status",
        "{\"status\":\"" + status + "\"}");
  }

}
