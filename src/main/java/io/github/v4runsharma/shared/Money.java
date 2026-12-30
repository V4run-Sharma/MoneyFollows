package io.github.v4runsharma.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;

/** An amount in one currency, always held at that currency's scale so that equals is safe. */
public record Money(BigDecimal amount, Currency currency) {

  /** The only currency that is switched on. */
  public static final Currency INR = Currency.getInstance("INR");

  /**
   * @throws ArithmeticException if the amount has more decimals than the currency allows
   */
  public Money {
    amount = amount.setScale(currency.getDefaultFractionDigits(), RoundingMode.UNNECESSARY);
  }

  public Money plus(Money other) {
    requireSameCurrency(other);
    return new Money(amount.add(other.amount), currency);
  }

  public Money minus(Money other) {
    requireSameCurrency(other);
    return new Money(amount.subtract(other.amount), currency);
  }

  public boolean isLessThan(Money other) {
    requireSameCurrency(other);
    return amount.compareTo(other.amount) < 0;
  }

  private void requireSameCurrency(Money other) {
    if (!currency.equals(other.currency)) {
      throw new DomainException(ErrorCode.CURRENCY_MISMATCH);
    }
  }

}
