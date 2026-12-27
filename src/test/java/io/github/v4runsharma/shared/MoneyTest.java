package io.github.v4runsharma.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class MoneyTest {

  @Test
  void treatsEqualAmountsWithDifferentScalesAsEqual() {
    assertThat(rupees("100")).isEqualTo(rupees("100.00")).isEqualTo(rupees("100.0000"));
  }

  @Test
  void rejectsFractionsOfAPaisaInsteadOfRounding() {
    assertThatThrownBy(() -> rupees("1.005")).isInstanceOf(ArithmeticException.class);
  }

  @Test
  void addsAndSubtractsExactly() {
    assertThat(rupees("0.10").plus(rupees("0.20"))).isEqualTo(rupees("0.30"));
    assertThat(rupees("100").minus(rupees("0.01"))).isEqualTo(rupees("99.99"));
  }

  @Test
  void compares() {
    assertThat(rupees("9.99").isLessThan(rupees("10"))).isTrue();
    assertThat(rupees("10").isLessThan(rupees("10.00"))).isFalse();
  }

  @Test
  void refusesToMixCurrencies() {
    Money dollars = new Money(BigDecimal.ONE, Currency.getInstance("USD"));

    assertThatThrownBy(() -> rupees("1").plus(dollars))
        .isInstanceOfSatisfying(DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.CURRENCY_MISMATCH));
  }

  private static Money rupees(String amount) {
    return new Money(new BigDecimal(amount), Currency.getInstance("INR"));
  }

}
