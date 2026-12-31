package com.marketplace.order.architecture.fixture.querytodomainmodel.application.query;

import com.marketplace.order.architecture.fixture.querytodomainmodel.domain.Order;

/** Violation: a query depending on the aggregate instead of its own read model. */
public class AggregateLoadingFindOrder {

    private Order order;
}
