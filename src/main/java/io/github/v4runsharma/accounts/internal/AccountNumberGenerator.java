package io.github.v4runsharma.accounts.internal;

import org.springframework.stereotype.Component;

/** 12 digits: 11 from a sequence, which prevents duplicates, then a Luhn check digit. */
@Component
class AccountNumberGenerator {

  private final AccountRepository accounts;

  AccountNumberGenerator(AccountRepository accounts) {
    this.accounts = accounts;
  }

  String next() {
    String body = Long.toString(accounts.nextAccountSequence());
    return body + checkDigit(body);
  }

  static int checkDigit(String body) {
    int sum = 0;
    for (int i = 0; i < body.length(); i++) {
      // Counting from the right, every other digit is doubled, starting with the first
      int digit = body.charAt(body.length() - 1 - i) - '0';
      if (i % 2 == 0) {
        digit *= 2;
        if (digit > 9) {
          digit -= 9;
        }
      }
      sum += digit;
    }
    return (10 - sum % 10) % 10;
  }

}
