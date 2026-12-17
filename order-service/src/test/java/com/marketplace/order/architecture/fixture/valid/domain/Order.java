package com.marketplace.order.architecture.fixture.valid.domain;

/** Conforming domain class: plain JDK only. */
public record Order(String id) {

    public Order {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
    }
}
