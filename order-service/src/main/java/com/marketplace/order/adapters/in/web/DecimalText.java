package com.marketplace.order.adapters.in.web;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * The only text form of amounts and rates in the API: digits with an optional decimal point and
 * digits after it, such as {@code 41390.00}. No currency symbols, thousands separators, signs or
 * scientific notation; the currency travels in its own field.
 */
final class DecimalText {

    private static final Pattern FORMAT = Pattern.compile("\\d+(\\.\\d+)?");

    private DecimalText() {}

    static String of(BigDecimal value) {
        String text = value.toPlainString();
        if (!isValid(text)) {
            throw new IllegalStateException("value cannot be written as an API decimal: " + text);
        }
        return text;
    }

    static boolean isValid(String text) {
        return FORMAT.matcher(text).matches();
    }
}
