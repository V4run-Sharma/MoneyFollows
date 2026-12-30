package io.github.v4runsharma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class HistoryIT extends ApiTest {

  @Test
  void listsTheNewestEntriesFirst() throws Exception {
    TestBrowser asha = customer();
    Account account = account(asha, "100");
    Account other = account(asha, "0");
    transfer(asha, transferBody(account, other, "40").put("description", "Rent"), newKey());

    JSONObject page = history(asha, account, "").body();
    assertThat(page.isNull("nextCursor")).isTrue();
    assertThat(amounts(page)).containsExactly("40.00", "100.00");
    JSONObject newest = page.getJSONArray("items").getJSONObject(0);
    assertThat(newest.getString("type")).isEqualTo("TRANSFER");
    assertThat(newest.getString("direction")).isEqualTo("DEBIT");
    assertThat(newest.get("balanceAfter")).isEqualTo("60.00");
    assertThat(newest.getString("currency")).isEqualTo("INR");
    assertThat(newest.getString("description")).isEqualTo("Rent");
    assertThat(asha.get("/api/v1/transactions/" + newest.getString("transactionId")).status())
        .isEqualTo(200);
    assertThat(amounts(history(admin(), account, "").body())).hasSize(2);
  }

  @Test
  void filtersByTypeAndTime() throws Exception {
    TestBrowser asha = customer();
    TestBrowser admin = admin();
    Account account = account(asha, "0");
    for (String amount : new String[] {"1", "2", "3"}) {
      deposit(admin, account.id(), amount);
    }
    withdraw(admin, account.id(), "4");
    List<String> times = new ArrayList<>();
    history(asha, account, "").body().getJSONArray("items")
        .forEach(item -> times.add(((JSONObject) item).getString("createdAt")));

    assertThat(amounts(history(asha, account, "?type=WITHDRAWAL").body())).containsExactly("4.00");
    assertThat(amounts(history(asha, account, "?type=TRANSFER").body())).isEmpty();
    // From the second deposit, included, up to the third, not included
    assertThat(amounts(history(asha, account,
        "?from=" + times.get(2) + "&to=" + times.get(1)).body())).containsExactly("2.00");
    assertThat(amounts(history(asha, account,
        "?type=DEPOSIT&limit=1&from=" + times.get(2)).body())).containsExactly("3.00");
  }

  @Test
  void pagingNeitherSkipsNorRepeatsWhileEntriesArrive() throws Exception {
    TestBrowser asha = customer();
    TestBrowser admin = admin();
    Account account = account(asha, "0");
    List<String> expected = new ArrayList<>();
    for (int i = 1; i <= 7; i++) {
      deposit(admin, account.id(), String.valueOf(i));
      expected.addFirst(i + ".00");
    }

    List<String> seen = new ArrayList<>();
    String cursor = null;
    do {
      JSONObject page = history(asha, account,
          "?limit=3" + (cursor == null ? "" : "&cursor=" + cursor)).body();
      seen.addAll(amounts(page));
      cursor = page.isNull("nextCursor") ? null : page.getString("nextCursor");
      deposit(admin, account.id(), "99");
    } while (cursor != null);
    assertThat(seen).isEqualTo(expected);
  }

  @Test
  void aFullLastPageHasNoCursor() throws Exception {
    TestBrowser asha = customer();
    Account account = account(asha, "1");
    assertThat(history(asha, account, "?limit=1").body().isNull("nextCursor")).isTrue();
  }

  @Test
  void capsTheLimitAndRejectsBadInput() throws Exception {
    TestBrowser asha = customer();
    Account account = account(asha, "1");
    assertThat(history(asha, account, "?limit=1000").status()).isEqualTo(200);
    for (String query : new String[] {
        "?limit=0", "?limit=x", "?cursor=!!", "?cursor=YWJj", "?type=GIFT", "?from=yesterday"}) {
      var reply = history(asha, account, query);
      assertThat(reply.status()).as(query).isEqualTo(400);
      assertThat(reply.code()).isEqualTo("VALIDATION_FAILED");
    }
  }

  private static TestBrowser.Reply history(TestBrowser browser, Account account, String query)
      throws Exception {
    return browser.get("/api/v1/accounts/" + account.id() + "/transactions" + query);
  }

  private static List<String> amounts(JSONObject page) {
    List<String> amounts = new ArrayList<>();
    page.getJSONArray("items")
        .forEach(item -> amounts.add(((JSONObject) item).getString("amount")));
    return amounts;
  }

}
