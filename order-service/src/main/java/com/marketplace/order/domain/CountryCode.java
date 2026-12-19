package com.marketplace.order.domain;

import java.util.regex.Pattern;

/** ISO 3166-1 alpha-2 country code, used both for markets and for where a seller is located. */
public record CountryCode(String value) {

    private static final Pattern ALPHA_2 = Pattern.compile("[A-Z]{2}");

    public CountryCode {
        if (value == null || !ALPHA_2.matcher(value).matches()) {
            throw new IllegalArgumentException("country code must be two uppercase letters: " + value);
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
