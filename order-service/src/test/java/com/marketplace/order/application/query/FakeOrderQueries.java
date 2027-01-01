package com.marketplace.order.application.query;

import com.marketplace.order.application.query.port.OrderQueries;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.OrderId;
import java.util.List;
import java.util.Optional;

/** The port in memory: finds the given orders, and records what the list was asked for. */
final class FakeOrderQueries implements OrderQueries {

    private final List<OrderDetail> details;
    private final List<OrderSummary> summaries;
    ListOrdersQuery asked;

    FakeOrderQueries(List<OrderDetail> details, List<OrderSummary> summaries) {
        this.details = details;
        this.summaries = summaries;
    }

    @Override
    public Optional<OrderDetail> findOrder(OrderId orderId, BuyerId buyerId) {
        return details.stream()
                .filter(order -> order.orderId().equals(orderId) && order.buyerId().equals(buyerId))
                .findFirst();
    }

    @Override
    public List<OrderSummary> findOrders(BuyerId buyerId, Period period, Optional<CountryCode> market,
            Optional<OrderPosition> after, int maxOrders, boolean withLines) {
        asked = new ListOrdersQuery(buyerId, Optional.of(period.from()), Optional.of(period.to()), market, after,
                maxOrders, withLines);
        return summaries;
    }
}
