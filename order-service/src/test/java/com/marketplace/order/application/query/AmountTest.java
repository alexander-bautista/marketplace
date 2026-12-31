package com.marketplace.order.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class AmountTest {

    static String shown(String stored, String currency) {
        return new Amount(new BigDecimal(stored), Currency.getInstance(currency)).value().toPlainString();
    }

    @Test
    void hasTheDecimalsOfItsCurrency() {
        assertThat(shown("41390.0000", "COP")).isEqualTo("41390.00");
        assertThat(shown("10.5000", "USD")).isEqualTo("10.50");
        assertThat(shown("1000.0000", "JPY")).isEqualTo("1000");
        assertThat(shown("0.0000", "USD")).isEqualTo("0.00");
    }

    @Test
    void keepsAnyExtraDecimalInsteadOfFailingOrRounding() {
        assertThat(shown("10.1250", "USD")).isEqualTo("10.125");
    }
}
