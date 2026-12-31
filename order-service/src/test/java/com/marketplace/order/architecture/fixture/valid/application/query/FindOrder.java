package com.marketplace.order.architecture.fixture.valid.application.query;

import com.marketplace.order.architecture.fixture.valid.domain.BuyerId;
import com.marketplace.order.architecture.fixture.valid.domain.CountryCode;
import com.marketplace.order.architecture.fixture.valid.domain.OrderId;

/** Conforming query: uses only identifiers from the domain. */
public class FindOrder {

    public String find(OrderId orderId, BuyerId buyerId, CountryCode market) {
        return orderId.value() + buyerId.value() + market.value();
    }
}
