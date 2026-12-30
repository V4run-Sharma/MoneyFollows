package io.github.v4runsharma;

import static org.assertj.core.api.Assertions.assertThat;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class CashIT extends ApiTest {

  @Test
  void anAdminDepositsAndWithdraws() throws Exception {
    TestBrowser owner = customer();
    Account account = account(owner, "0");
    TestBrowser admin = admin();

    var deposited = admin.json("POST", "/api/v1/accounts/" + account.id() + "/deposits",
        "{\"amount\":\"125000.5\",\"description\":\"  Opening cash \"}",
        "Idempotency-Key", newKey());
    assertThat(deposited.status()).isEqualTo(201);
    assertThat(deposited.body().getString("type")).isEqualTo("DEPOSIT");
    assertThat(deposited.body().get("amount")).isEqualTo("125000.50");
    assertThat(deposited.body().getString("description")).isEqualTo("Opening cash");
    JSONObject entry = deposited.body().getJSONArray("entries").getJSONObject(0);
    assertThat(entry.getString("accountNumber")).isEqualTo(account.number());
    assertThat(entry.getString("direction")).isEqualTo("CREDIT");
    assertThat(entry.get("balanceAfter")).isEqualTo("125000.50");

    var withdrawn = withdraw(admin, account.id(), "0.50");
    assertThat(withdrawn.status()).isEqualTo(201);
    assertThat(owner.get("/api/v1/accounts/" + account.id()).body().get("balance"))
        .isEqualTo("125000.00");
    assertThat(owner.get("/api/v1/transactions/" + withdrawn.body().getString("id")).status())
        .isEqualTo(200);
  }

  @Test
  void customersCannotTouchCash() throws Exception {
    TestBrowser owner = customer();
    Account account = account(owner, "10");
    assertThat(deposit(owner, account.id(), "1").status()).isEqualTo(403);
    assertThat(withdraw(owner, account.id(), "1").status()).isEqualTo(403);
    assertThat(balance(account)).isEqualByComparingTo("10");
  }

  @Test
  void refusesToOverdrawAndToUseAnInactiveAccount() throws Exception {
    Account account = account(customer(), "10");
    TestBrowser admin = admin();
    var tooMuch = withdraw(admin, account.id(), "10.01");
    assertThat(tooMuch.status()).isEqualTo(422);
    assertThat(tooMuch.code()).isEqualTo("INSUFFICIENT_FUNDS");

    setStatus(admin, account.id(), "FROZEN");
    var frozen = deposit(admin, account.id(), "1");
    assertThat(frozen.status()).isEqualTo(409);
    assertThat(frozen.code()).isEqualTo("ACCOUNT_NOT_ACTIVE");
    assertThat(balance(account)).isEqualByComparingTo("10");
    assertThat(deposit(admin, newKey(), "1").code()).isEqualTo("ACCOUNT_NOT_FOUND");
  }

  @Test
  void rejectsBadAmountsAndKeys() throws Exception {
    Account account = account(customer(), "0");
    TestBrowser admin = admin();
    for (String amount : new String[] {
        "0", "0.00", "-1", "1.005", "1e3", "", " 1", "1,000", "1234567890123", "\u0661"}) {
      var reply = deposit(admin, account.id(), amount);
      assertThat(reply.status()).as(amount).isEqualTo(400);
      assertThat(reply.code()).isEqualTo("VALIDATION_FAILED");
    }
    for (String description : new String[] {"x".repeat(141), "a\u0000b"}) {
      assertThat(admin.json("POST", "/api/v1/accounts/" + account.id() + "/deposits",
          new JSONObject().put("amount", "1").put("description", description).toString(),
          "Idempotency-Key", newKey()).code()).isEqualTo("VALIDATION_FAILED");
    }

    var noKey = admin.json("POST", "/api/v1/accounts/" + account.id() + "/deposits",
        "{\"amount\":\"1\"}");
    assertThat(noKey.status()).isEqualTo(400);
    assertThat(noKey.code()).isEqualTo("IDEMPOTENCY_KEY_REQUIRED");
    assertThat(cash(admin, "deposits", account.id(), "1", "short").code())
        .isEqualTo("VALIDATION_FAILED");
    assertThat(entryCount(account)).isZero();
  }

}
