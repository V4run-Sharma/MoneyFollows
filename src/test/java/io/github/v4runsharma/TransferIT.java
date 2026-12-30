package io.github.v4runsharma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class TransferIT extends ApiTest {

  @Test
  void movesMoneyAndShowsEachSideOnlyItsOwnBalance() throws Exception {
    TestBrowser asha = customer();
    TestBrowser ravi = customer();
    Account from = account(asha, "50000");
    Account to = account(ravi, "0");

    var sent = transfer(asha, transferBody(from, to, "12500.50").put("description", "Rent"),
        newKey());
    assertThat(sent.status()).isEqualTo(201);
    JSONObject body = sent.body();
    assertThat(sent.headers().firstValue("Location"))
        .hasValue("/api/v1/transactions/" + body.getString("id"));
    assertThat(sent.headers().firstValue("Idempotency-Replayed")).isEmpty();
    assertThat(body.getString("type")).isEqualTo("TRANSFER");
    assertThat(body.get("amount")).isEqualTo("12500.50");
    assertThat(body.getString("currency")).isEqualTo("INR");
    assertThat(body.getString("description")).isEqualTo("Rent");
    String masked = "XXXXXXXX" + to.number().substring(8);
    assertEntries(body, from.number(), "37499.50", masked, null);

    var received = ravi.get("/api/v1/transactions/" + body.getString("id")).body();
    assertEntries(received, "XXXXXXXX" + from.number().substring(8), null, to.number(),
        "12500.50");
    var asAdmin = admin().get("/api/v1/transactions/" + body.getString("id")).body();
    assertEntries(asAdmin, from.number(), "37499.50", to.number(), "12500.50");
    assertThat(customer().get("/api/v1/transactions/" + body.getString("id")).status())
        .isEqualTo(404);
  }

  @Test
  void betweenOwnAccountsBothSidesAreVisible() throws Exception {
    TestBrowser asha = customer();
    Account from = account(asha, "100");
    Account to = account(asha, "0");
    assertEntries(transfer(asha, from, to, "40").body(), from.number(), "60.00", to.number(),
        "40.00");
  }

  @Test
  void refusesTransfersThatBreakARule() throws Exception {
    TestBrowser asha = customer();
    TestBrowser ravi = customer();
    Account from = account(asha, "100");
    Account to = account(ravi, "100");

    assertRefused(transfer(ravi, from, to, "1"), 404, "ACCOUNT_NOT_FOUND");
    assertRefused(transfer(asha, from, new Account("", "999999999991"), "1"), 404,
        "ACCOUNT_NOT_FOUND");
    assertRefused(transfer(asha, from, from, "1"), 422, "SAME_ACCOUNT");
    assertRefused(transfer(asha, from, to, "100.01"), 422, "INSUFFICIENT_FUNDS");
    assertRefused(transfer(admin(), from, to, "1"), 403, "FORBIDDEN");
    setStatus(admin(), to.id(), "FROZEN");
    assertRefused(transfer(asha, from, to, "1"), 409, "ACCOUNT_NOT_ACTIVE");

    assertThat(balance(from)).isEqualByComparingTo("100");
    assertThat(balance(to)).isEqualByComparingTo("100");
    assertThat(entryCount(from)).isOne();
  }

  @Test
  void rejectsBadInputBeforeCheckingThePassword() throws Exception {
    TestBrowser asha = customer();
    Account from = account(asha, "100");
    Account to = account(asha, "0");
    String typo = to.number().substring(0, 11) + (to.number().charAt(11) - '0' + 1) % 10;
    // More attempts than wrong passwords allowed, to show that these do not count
    for (JSONObject body : new JSONObject[] {
        transferBody(from, new Account("", typo), "1"),
        transferBody(from, new Account("", "12"), "1"),
        transferBody(from, to, "0"),
        transferBody(from, to, "1").put("password", ""),
        transferBody(from, to, "1").put("fromAccountId", "abc"),
        new JSONObject()}) {
      assertRefused(transfer(asha, body, newKey()), 400, "VALIDATION_FAILED");
    }
    assertRefused(asha.json("POST", "/api/v1/transfers",
        transferBody(from, to, "1").toString()), 400, "IDEMPOTENCY_KEY_REQUIRED");
    assertThat(transfer(asha, from, to, "1").status()).isEqualTo(201);
  }

  @Test
  void everyResponseCarriesARequestId() throws Exception {
    assertThat(customer().get("/api/v1/accounts").headers().firstValue("X-Request-Id")
        .map(UUID::fromString)).isPresent();
  }

  private static void assertRefused(TestBrowser.Reply reply, int status, String code) {
    assertThat(reply.code()).isEqualTo(code);
    assertThat(reply.status()).isEqualTo(status);
  }

  private static void assertEntries(JSONObject transaction, String debited, String debitedBalance,
      String credited, String creditedBalance) {
    JSONArray entries = transaction.getJSONArray("entries");
    assertThat(entries.length()).isEqualTo(2);
    assertEntry(entries.getJSONObject(0), "DEBIT", debited, debitedBalance);
    assertEntry(entries.getJSONObject(1), "CREDIT", credited, creditedBalance);
  }

  private static void assertEntry(JSONObject entry, String direction, String number,
      String balanceAfter) {
    assertThat(entry.getString("direction")).isEqualTo(direction);
    assertThat(entry.getString("accountNumber")).isEqualTo(number);
    assertThat(entry.isNull("balanceAfter") ? null : entry.get("balanceAfter"))
        .isEqualTo(balanceAfter);
  }

}
