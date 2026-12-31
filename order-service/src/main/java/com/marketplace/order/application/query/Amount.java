package com.marketplace.order.application.query;

import java.math.BigDecimal;
import java.util.Currency;

/** An amount to show, with at least the decimals of its currency. It has no rules: what was stored is shown. */
public record Amount(BigDecimal value, Currency currency) {

    public Amount {
        value = withMinDecimals(value, Math.max(currency.getDefaultFractionDigits(), 0));
    }

    /** Drops the zeros that the database adds at the end, down to a number of decimals. */
    static BigDecimal withMinDecimals(BigDecimal value, int decimals) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < decimals ? stripped.setScale(decimals) : stripped;
    }
}
