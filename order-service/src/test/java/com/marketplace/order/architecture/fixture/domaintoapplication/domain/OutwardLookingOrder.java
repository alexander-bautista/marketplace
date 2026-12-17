package com.marketplace.order.architecture.fixture.domaintoapplication.domain;

import com.marketplace.order.architecture.fixture.domaintoapplication.adapters.OrderController;
import com.marketplace.order.architecture.fixture.domaintoapplication.application.PlaceOrder;

/** Violation: a domain class depending on the application and adapters layers. */
public class OutwardLookingOrder {

    private PlaceOrder placeOrder;
    private OrderController orderController;
}
