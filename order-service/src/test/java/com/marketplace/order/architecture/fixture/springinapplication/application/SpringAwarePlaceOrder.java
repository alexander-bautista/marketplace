package com.marketplace.order.architecture.fixture.springinapplication.application;

import org.springframework.util.Assert;

/** Violation: an application class depending on Spring. */
public class SpringAwarePlaceOrder {

    public void place(String orderId) {
        Assert.hasText(orderId, "orderId must not be blank");
    }
}
