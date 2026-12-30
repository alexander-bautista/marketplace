package com.marketplace.order.architecture.fixture.valid.adapters;

import com.marketplace.order.architecture.fixture.valid.application.command.PlaceOrder;
import com.marketplace.order.architecture.fixture.valid.domain.Order;
import org.springframework.util.Assert;

/** Conforming adapter: may depend on application, domain and Spring. */
public class OrderController {

    private final PlaceOrder placeOrder = new PlaceOrder();

    public Order create(String id) {
        Assert.hasText(id, "id must not be blank");
        return placeOrder.place(id);
    }
}
