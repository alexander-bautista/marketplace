package com.marketplace.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class MoneyTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final Currency COP = Currency.getInstance("COP");

    @Test
    void normalizesAmountToCurrencyFractionDigits() {
        assertThat(Money.of("10", USD)).isEqualTo(Money.of("10.00", USD));
        assertThat(Money.of("10", USD).amount()).isEqualByComparingTo("10.00");
        assertThat(Money.of("10", USD).amount().scale()).isEqualTo(2);
    }

    @Test
    void rejectsAmountWithMoreDecimalsThanTheCurrencyAllows() {
        assertThatThrownBy(() -> Money.of("10.001", USD)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNegativeAmounts() {
        assertThatThrownBy(() -> Money.of("-1", USD)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void multipliesByQuantity() {
        assertThat(Money.of("41390", COP).times(2)).isEqualTo(Money.of("82780", COP));
    }

    @Test
    void addsAmountsInTheSameCurrency() {
        assertThat(Money.of("10.00", USD).plus(Money.of("5.50", USD))).isEqualTo(Money.of("15.50", USD));
    }

    @Test
    void refusesToAddDifferentCurrencies() {
        assertThatThrownBy(() -> Money.of("10", USD).plus(Money.of("10", COP)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("USD")
                .hasMessageContaining("COP");
    }

    @Test
    void zeroIsTheNeutralElement() {
        assertThat(Money.zero(USD).plus(Money.of("3.25", USD))).isEqualTo(Money.of("3.25", USD));
    }

    @Test
    void constructorTakesBigDecimal() {
        assertThat(new Money(new BigDecimal("7.5"), USD)).isEqualTo(Money.of("7.50", USD));
    }
}
