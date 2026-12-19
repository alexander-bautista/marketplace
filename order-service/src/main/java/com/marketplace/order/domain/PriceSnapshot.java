package com.marketplace.order.domain;

import java.util.Objects;
import java.util.Optional;

/**
 * A unit price as the pricing context published it for one market: the local price the buyer pays,
 * the reference price the seller set, and the rate used between them.
 */
public record PriceSnapshot(Money local, Money reference, Optional<ExchangeRate> fx) {

    public PriceSnapshot {
        Objects.requireNonNull(local, "local");
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(fx, "fx");
        boolean sameCurrency = local.currency().equals(reference.currency());
        if (fx.isEmpty() && !sameCurrency) {
            throw new IllegalArgumentException("an exchange rate is required from "
                    + reference.currency() + " to " + local.currency());
        }
        fx.ifPresent(rate -> {
            if (!rate.from().equals(reference.currency()) || !rate.to().equals(local.currency())) {
                throw new IllegalArgumentException("exchange rate " + rate.from() + "->" + rate.to()
                        + " does not match " + reference.currency() + "->" + local.currency());
            }
        });
    }
}
