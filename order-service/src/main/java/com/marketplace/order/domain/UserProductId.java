package com.marketplace.order.domain;

/** Identifier of a user product: the global product definition an item represents. */
public record UserProductId(String value) {

    public UserProductId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("UserProductId must not be blank");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
