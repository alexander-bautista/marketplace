package com.marketplace.order.architecture.fixture.springindomain.domain;

import org.springframework.util.Assert;

/** Violation: a domain class depending on Spring. */
public record SpringAwareOrder(String id) {

    public SpringAwareOrder {
        Assert.hasText(id, "id must not be blank");
    }
}
