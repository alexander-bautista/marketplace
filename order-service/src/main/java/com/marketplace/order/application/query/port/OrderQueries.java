package com.marketplace.order.application.query.port;

import com.marketplace.order.application.query.OrderDetail;
import com.marketplace.order.application.query.OrderSummary;
import com.marketplace.order.application.query.Period;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.OrderId;
import java.util.List;
import java.util.Optional;

/** Outbound port to read orders. Every method asks for the buyer, so none can return an order of another one. */
public interface OrderQueries {

    Optional<OrderDetail> findOrder(OrderId orderId, BuyerId buyerId);

    /** The newest orders of the period, at most {@code maxOrders}. Without a market, those of every market. */
    List<OrderSummary> findOrders(BuyerId buyerId, Period period, Optional<CountryCode> market, int maxOrders);
}
