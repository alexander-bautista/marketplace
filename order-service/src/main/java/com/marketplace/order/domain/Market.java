package com.marketplace.order.domain;

import java.util.Currency;
import java.util.Objects;

/** A country where the marketplace operates, with the currency its buyers pay in. */
public record Market(CountryCode code, Currency currency) {

    public Market {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(currency, "currency");
    }
}
