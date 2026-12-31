package com.marketplace.order.application.query.port;

import com.marketplace.order.application.query.OrderDetail;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.OrderId;
import java.util.Optional;

/** Outbound port to read orders. Every method asks for the buyer, so none can return an order of another one. */
public interface OrderQueries {

    Optional<OrderDetail> findOrder(OrderId orderId, BuyerId buyerId);
}
