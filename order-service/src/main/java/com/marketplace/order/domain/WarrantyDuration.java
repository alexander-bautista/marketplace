package com.marketplace.order.domain;

import java.util.Objects;

/** A warranty duration kept exactly as declared: "12 MONTHS" is not converted to days. */
public record WarrantyDuration(int value, DurationUnit unit) {

    public WarrantyDuration {
        Objects.requireNonNull(unit, "unit");
        if (value <= 0) {
            throw new IllegalArgumentException("warranty duration must be positive: " + value);
        }
    }
}
