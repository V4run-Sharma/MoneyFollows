package io.github.v4runsharma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class OwnershipIT extends ApiTest {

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
  void anotherCustomersTransactionsLookMissing() throws Exception {
    String id = open(customer(), "SAVINGS").body().getString("id");
    String transactionId = deposit(admin(), id, "10").body().getString("id");
    TestBrowser other = customer();

    var history = other.get("/api/v1/accounts/" + id + "/transactions");
    assertThat(history.status()).isEqualTo(404);
    assertThat(history.code()).isEqualTo("ACCOUNT_NOT_FOUND");
    var theirs = other.get("/api/v1/transactions/" + transactionId);
    var missing = other.get("/api/v1/transactions/" + UUID.randomUUID());
    assertThat(theirs.status()).isEqualTo(404);
    assertThat(theirs.code()).isEqualTo("TRANSACTION_NOT_FOUND");
    assertThat(theirs.body().getString("detail")).isEqualTo(missing.body().getString("detail"));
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

    deposit(admin, account.getString("id"), "0.01");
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

}
