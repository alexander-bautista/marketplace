package com.marketplace.order.domain;

/** Identifier of a buyer, global across markets. */
public record BuyerId(String value) {

    public BuyerId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("BuyerId must not be blank");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
