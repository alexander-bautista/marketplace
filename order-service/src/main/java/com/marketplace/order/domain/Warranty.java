package com.marketplace.order.domain;

import java.util.Objects;

/** Warranty offered with an item in a market, copied into the order at purchase time. */
public record Warranty(WarrantyType type, WarrantyDuration duration) {

    public Warranty {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(duration, "duration");
    }
}
