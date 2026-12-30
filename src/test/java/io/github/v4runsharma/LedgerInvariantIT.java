package io.github.v4runsharma;

import static io.github.v4runsharma.Parallel.together;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class LedgerInvariantIT extends ApiTest {

  @Test
  void entriesExplainEveryBalanceAfterRandomOperations() throws Exception {
    long seed = System.nanoTime();
    TestBrowser admin = admin();
    TestBrowser asha = customer();
    List<Account> accounts = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      accounts.add(account(asha, "500"));
    }

    var statuses = together(8, worker -> () -> {
      Random random = new Random(seed + worker);
      List<Integer> seen = new ArrayList<>();
      for (int i = 0; i < 25; i++) {
        Account one = accounts.get(random.nextInt(4));
        Account other = accounts.get(random.nextInt(4));
        String amount = random.nextInt(300) + "." + random.nextInt(10, 100);
        seen.add(switch (random.nextInt(4)) {
          case 0 -> deposit(admin, one.id(), amount).status();
          case 1 -> withdraw(admin, one.id(), amount).status();
          default -> transfer(asha, one, other, amount).status();
        });
      }
      return seen;
    });

    // 422 is not enough money, or the same account twice
    assertThat(statuses.stream().flatMap(List::stream)).as("seed %d", seed)
        .contains(201, 422).containsOnly(201, 422);
    assertEntriesExplainEveryBalance();
    assertThat(jdbc.queryForList("""
        SELECT t.id FROM transactions t JOIN transaction_entries e ON e.transaction_id = t.id
        GROUP BY t.id, t.type, t.amount
        HAVING count(*) <> CASE t.type WHEN 'TRANSFER' THEN 2 ELSE 1 END
            OR bool_or(e.amount <> t.amount)
            OR (t.type = 'TRANSFER' AND count(DISTINCT e.direction) <> 2)
        """)).isEmpty();
  }

}
