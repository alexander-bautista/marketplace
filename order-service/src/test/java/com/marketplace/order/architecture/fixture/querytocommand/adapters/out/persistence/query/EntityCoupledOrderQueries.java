package com.marketplace.order.architecture.fixture.querytocommand.adapters.out.persistence.query;

import com.marketplace.order.architecture.fixture.querytocommand.adapters.out.persistence.command.OrderEntity;

/** Violation: the persistence of queries depending on that of commands. */
public class EntityCoupledOrderQueries {

    private OrderEntity entity;
}
