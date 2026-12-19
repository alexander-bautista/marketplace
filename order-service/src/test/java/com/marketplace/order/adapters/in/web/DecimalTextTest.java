package com.marketplace.order.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DecimalTextTest {

    @Test
    void writesDigitsAndAnOptionalDecimalPointOnly() {
        assertThat(DecimalText.of(new BigDecimal("41390.00"))).isEqualTo("41390.00");
        assertThat(DecimalText.of(new BigDecimal("10"))).isEqualTo("10");
    }

    @Test
    void neverWritesScientificNotation() {
        assertThat(DecimalText.of(new BigDecimal("1E+7"))).isEqualTo("10000000");
    }

    @Test
    void acceptsOnlyThePlainDecimalFormat() {
        assertThat(DecimalText.isValid("41390.00")).isTrue();
        assertThat(DecimalText.isValid("10")).isTrue();
        assertThat(DecimalText.isValid("$10.00")).isFalse();
        assertThat(DecimalText.isValid("€10")).isFalse();
        assertThat(DecimalText.isValid("10,00")).isFalse();
        assertThat(DecimalText.isValid("1,000.00")).isFalse();
        assertThat(DecimalText.isValid("1E+7")).isFalse();
        assertThat(DecimalText.isValid("-10.00")).isFalse();
        assertThat(DecimalText.isValid(" 10")).isFalse();
        assertThat(DecimalText.isValid("10.")).isFalse();
        assertThat(DecimalText.isValid(".5")).isFalse();
    }

    @Test
    void refusesToWriteANegativeValue() {
        assertThatThrownBy(() -> DecimalText.of(new BigDecimal("-1.00"))).isInstanceOf(IllegalStateException.class);
    }
}
