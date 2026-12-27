package io.github.v4runsharma.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AccountNumberGeneratorTest {

  @Test
  void appendsALuhnCheckDigit() {
    // The textbook Luhn example, 7992739871 -> 3
    assertThat(AccountNumberGenerator.checkDigit("7992739871")).isEqualTo(3);
    assertThat(AccountNumberGenerator.checkDigit("10000000001")).isEqualTo(6);
  }

  @Test
  void everySingleDigitTypoChangesTheResult() {
    String body = "10000000042";
    int expected = AccountNumberGenerator.checkDigit(body);
    for (int i = 0; i < body.length(); i++) {
      for (char digit = '0'; digit <= '9'; digit++) {
        if (digit != body.charAt(i)) {
          String typo = body.substring(0, i) + digit + body.substring(i + 1);
          assertThat(AccountNumberGenerator.checkDigit(typo)).isNotEqualTo(expected);
        }
      }
    }
  }

}
