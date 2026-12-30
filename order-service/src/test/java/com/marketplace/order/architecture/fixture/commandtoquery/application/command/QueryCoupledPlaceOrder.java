package com.marketplace.order.architecture.fixture.commandtoquery.application.command;

import com.marketplace.order.architecture.fixture.commandtoquery.application.query.FindOrder;

/** Violation: a command depending on a query. */
public class QueryCoupledPlaceOrder {

    private FindOrder findOrder;
}
