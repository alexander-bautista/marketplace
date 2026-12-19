package com.marketplace.order.application;

/** Inbound port: create an order for a buyer in a market. */
public interface CreateOrderUseCase {

    CreateOrderResult create(CreateOrderCommand command);
}
