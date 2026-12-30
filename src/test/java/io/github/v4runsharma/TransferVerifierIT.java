package io.github.v4runsharma;

import static io.github.v4runsharma.Parallel.together;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TransferVerifierIT extends ApiTest {

  private final String email = UUID.randomUUID() + "@example.test";
  private TestBrowser asha;
  private Account from;
  private Account to;

  @BeforeEach
  void openAccounts() throws Exception {
    asha = customer("Asha", email);
    from = account(asha, "100");
    to = account(asha, "0");
  }

  @Test
  void aWrongPasswordMovesNothingAndKeepsTheKeyUsable() throws Exception {
    String key = newKey();
    var wrong = transfer(asha, transferBody(from, to, "10").put("password", "wrong"), key);
    assertThat(wrong.status()).isEqualTo(403);
    assertThat(wrong.code()).isEqualTo("REAUTHENTICATION_FAILED");
    assertThat(balance(from)).isEqualByComparingTo("100");
    assertThat(transfer(asha, transferBody(from, to, "10"), key).status()).isEqualTo(201);
  }

  @Test
  void locksAfterFiveWrongPasswordsAndUnlocksLater() throws Exception {
    for (int i = 0; i < 5; i++) {
      assertThat(guess().code()).isEqualTo("REAUTHENTICATION_FAILED");
    }
    // Even the right password is refused now
    var locked = transfer(asha, from, to, "10");
    assertThat(locked.status()).isEqualTo(429);
    assertThat(locked.code()).isEqualTo("VERIFICATION_LOCKED");
    assertThat(Integer.parseInt(locked.headers().firstValue("Retry-After").orElseThrow()))
        .isBetween(840, 900);

    jdbc.update("UPDATE users SET verification_locked_until = now() - interval '1 second' "
        + "WHERE email = ?", email);
    // The count starts again, so one more mistake does not lock at once
    assertThat(guess().code()).isEqualTo("REAUTHENTICATION_FAILED");
    assertThat(transfer(asha, from, to, "10").status()).isEqualTo(201);
  }

  @Test
  void theRightPasswordResetsTheCount() throws Exception {
    for (int round = 0; round < 2; round++) {
      for (int i = 0; i < 4; i++) {
        assertThat(guess().code()).isEqualTo("REAUTHENTICATION_FAILED");
      }
      assertThat(transfer(asha, from, to, "10").status()).isEqualTo(201);
    }
  }

  @Test
  void parallelTransfersWithTheRightPasswordDoNotLock() throws Exception {
    var codes = together(20, _ -> () -> transfer(asha, from, to, "10").code());
    assertThat(codes).filteredOn(""::equals).hasSize(10);
    assertThat(codes).filteredOn("INSUFFICIENT_FUNDS"::equals).hasSize(10);
    assertThat(balance(from)).isZero();
  }

  @Test
  void parallelGuessesCannotGetPastTheLimit() throws Exception {
    var codes = together(20, _ -> () -> guess().code());
    assertThat(codes).filteredOn("REAUTHENTICATION_FAILED"::equals).hasSize(5);
    assertThat(codes).filteredOn("VERIFICATION_LOCKED"::equals).hasSize(15);
  }

  private TestBrowser.Reply guess() throws Exception {
    return transfer(asha, transferBody(from, to, "10").put("password", "wrong"), newKey());
  }

}
