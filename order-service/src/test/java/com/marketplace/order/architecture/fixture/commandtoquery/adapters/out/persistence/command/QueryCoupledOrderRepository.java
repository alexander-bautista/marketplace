package com.marketplace.order.architecture.fixture.commandtoquery.adapters.out.persistence.command;

import com.marketplace.order.architecture.fixture.commandtoquery.adapters.out.persistence.query.SqlOrderQueries;

/** Violation: the persistence of commands depending on that of queries. */
public class QueryCoupledOrderRepository {

    private SqlOrderQueries queries;
}
