package com.marketplace.order.application.query;

import com.marketplace.order.application.query.GetOrderResult.Found;
import com.marketplace.order.application.query.GetOrderResult.NotFound;
import com.marketplace.order.application.query.port.OrderQueries;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.OrderId;
import java.util.Objects;

public final class GetOrderService implements GetOrderUseCase {

    private final OrderQueries orders;

    public GetOrderService(OrderQueries orders) {
        this.orders = Objects.requireNonNull(orders, "orders");
    }

    @Override
    public GetOrderResult get(OrderId orderId, BuyerId buyerId) {
        return orders.findOrder(orderId, buyerId)
                .<GetOrderResult>map(Found::new)
                .orElseGet(() -> new NotFound(orderId));
    }
}
