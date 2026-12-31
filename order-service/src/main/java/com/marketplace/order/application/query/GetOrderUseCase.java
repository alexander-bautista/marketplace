package com.marketplace.order.application.query;

import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.OrderId;

/** Inbound port: read one order of a buyer. */
public interface GetOrderUseCase {

    GetOrderResult get(OrderId orderId, BuyerId buyerId);
}
