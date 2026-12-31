package com.marketplace.order.architecture.fixture.querytocommand.application.query;

import com.marketplace.order.architecture.fixture.querytocommand.application.command.PlaceOrder;

/** Violation: a query depending on a command. */
public class CommandCoupledFindOrder {

    private PlaceOrder placeOrder;
}
