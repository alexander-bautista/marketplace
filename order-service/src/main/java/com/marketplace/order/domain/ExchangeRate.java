package com.marketplace.order.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.Objects;

/**
 * The rate the pricing context used to derive a local price from a reference price. Stored, never
 * applied. A rate keeps up to {@value #MAX_DECIMALS} decimals, so rates below one such as COP to USD
 * 0.000242 keep their precision; one with more is rejected, never rounded. Trailing zeros are dropped
 * down to {@value #MIN_DECIMALS} decimals, so equal rates are equal values and 4139 reads 4139.00.
 */
public record ExchangeRate(Currency from, Currency to, BigDecimal rate, Instant asOf, String source) {

    public static final int MAX_DECIMALS = 8;
    public static final int MIN_DECIMALS = 2;

    public ExchangeRate {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(rate, "rate");
        Objects.requireNonNull(asOf, "asOf");
        if (rate.signum() <= 0) {
            throw new IllegalArgumentException("rate must be positive: " + rate);
        }
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("source must not be blank");
        }
        BigDecimal normalized = rate.stripTrailingZeros();
        if (normalized.scale() > MAX_DECIMALS) {
            throw new IllegalArgumentException("rate must have at most " + MAX_DECIMALS + " decimals: " + rate);
        }
        rate = normalized.scale() < MIN_DECIMALS ? normalized.setScale(MIN_DECIMALS) : normalized;
    }
}
