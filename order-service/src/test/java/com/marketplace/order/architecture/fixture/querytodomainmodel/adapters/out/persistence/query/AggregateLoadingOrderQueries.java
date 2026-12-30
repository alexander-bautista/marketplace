package com.marketplace.order.architecture.fixture.querytodomainmodel.adapters.out.persistence.query;

import com.marketplace.order.architecture.fixture.querytodomainmodel.domain.Order;

/** Violation: the persistence of queries depending on the aggregate. */
public class AggregateLoadingOrderQueries {

    private Order order;
}
