package com.marketplace.order.domain;

/** Identifier of an item: the same in every market where it is offered. */
public record ItemId(String value) {

    public ItemId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("ItemId must not be blank");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
