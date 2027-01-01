package com.marketplace.order.adapters.in.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.marketplace.order.adapters.in.web.OrderResponse.MoneyResponse;
import com.marketplace.order.application.query.ListOrdersQuery;
import com.marketplace.order.application.query.ListOrdersResult.Listed;
import com.marketplace.order.application.query.OrderSummary;
import java.time.Instant;
import java.util.List;

/** A page of the orders of a buyer as returned by the API. {@code next} is the link to the next page, or null. */
record OrderListResponse(List<SummaryResponse> orders, PeriodResponse period, String next) {

    record PeriodResponse(Instant from, Instant to) {}

    record LineResponse(String itemId, String title, int quantity, MoneyResponse buyerUnitPrice,
            MoneyResponse buyerTotal) {

        static LineResponse of(OrderSummary.Line line) {
            return new LineResponse(line.itemId(), line.title(), line.quantity(), MoneyResponse.of(line.unitPrice()),
                    MoneyResponse.of(line.total()));
        }
    }

    /** Without {@code include=lines}, the field of the lines is absent. */
    record SummaryResponse(String orderId, String status, String market, String sellerId, Instant createdAt,
            MoneyResponse buyerTotal, int lineCount,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<LineResponse> lines) {

        static SummaryResponse of(OrderSummary order) {
            return new SummaryResponse(order.orderId().toString(), order.status(), order.market().value(),
                    order.sellerId(), order.createdAt(), MoneyResponse.of(order.buyerTotal()), order.lineCount(),
                    order.lines().map(lines -> lines.stream().map(LineResponse::of).toList()).orElse(null));
        }
    }

    static OrderListResponse of(ListOrdersQuery query, Listed listed) {
        return new OrderListResponse(listed.orders().stream().map(SummaryResponse::of).toList(),
                new PeriodResponse(listed.period().from(), listed.period().to()),
                listed.next().map(last -> PageLink.next(query, listed.period(), last)).orElse(null));
    }
}
