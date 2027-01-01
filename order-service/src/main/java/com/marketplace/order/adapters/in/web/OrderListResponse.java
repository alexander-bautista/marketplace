package com.marketplace.order.adapters.in.web;

import com.marketplace.order.adapters.in.web.OrderResponse.MoneyResponse;
import com.marketplace.order.application.query.ListOrdersResult.Listed;
import com.marketplace.order.application.query.OrderSummary;
import java.time.Instant;
import java.util.List;

/** The orders of a buyer as returned by the API, with the period that was used. */
record OrderListResponse(List<SummaryResponse> orders, PeriodResponse period) {

    record PeriodResponse(Instant from, Instant to) {}

    record SummaryResponse(String orderId, String status, String market, String sellerId, Instant createdAt,
            MoneyResponse buyerTotal, int lineCount) {

        static SummaryResponse of(OrderSummary order) {
            return new SummaryResponse(order.orderId().toString(), order.status(), order.market().value(),
                    order.sellerId(), order.createdAt(), MoneyResponse.of(order.buyerTotal()), order.lineCount());
        }
    }

    static OrderListResponse of(Listed listed) {
        return new OrderListResponse(listed.orders().stream().map(SummaryResponse::of).toList(),
                new PeriodResponse(listed.period().from(), listed.period().to()));
    }
}
