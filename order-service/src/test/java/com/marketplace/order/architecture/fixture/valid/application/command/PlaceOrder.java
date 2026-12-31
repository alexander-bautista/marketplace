package com.marketplace.order.architecture.fixture.valid.application.command;

import com.marketplace.order.architecture.fixture.valid.domain.Order;

/** Conforming application class: depends only on the domain. */
public class PlaceOrder {

    public Order place(String id) {
        return new Order(id);
    }
}
