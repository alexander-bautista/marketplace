package com.marketplace.order.application.query;

import com.marketplace.order.domain.OrderId;

/** Every outcome of {@link GetOrderUseCase} (ADR 0002). */
public sealed interface GetOrderResult {

    record Found(OrderDetail order) implements GetOrderResult {}

    /** The buyer has no order with this id. It may exist and belong to another buyer: nobody is told. */
    record NotFound(OrderId orderId) implements GetOrderResult {}
}
