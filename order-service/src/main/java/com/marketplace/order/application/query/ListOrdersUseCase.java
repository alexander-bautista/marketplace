package com.marketplace.order.application.query;

/** Inbound port: list the orders of a buyer. */
public interface ListOrdersUseCase {

    ListOrdersResult list(ListOrdersQuery query);
}
