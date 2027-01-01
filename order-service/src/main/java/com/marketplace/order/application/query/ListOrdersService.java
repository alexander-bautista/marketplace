package com.marketplace.order.application.query;

import com.marketplace.order.application.query.ListOrdersResult.InvalidPeriod;
import com.marketplace.order.application.query.ListOrdersResult.Listed;
import com.marketplace.order.application.query.port.OrderQueries;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class ListOrdersService implements ListOrdersUseCase {

    private static final int DEFAULT_MONTHS = 3;

    private final OrderQueries orders;
    private final Clock clock;

    public ListOrdersService(OrderQueries orders, Clock clock) {
        this.orders = Objects.requireNonNull(orders, "orders");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public ListOrdersResult list(ListOrdersQuery query) {
        Instant to = query.to().orElseGet(clock::instant);
        Instant from = query.from().orElseGet(() -> to.atOffset(ZoneOffset.UTC).minusMonths(DEFAULT_MONTHS).toInstant());
        if (!from.isBefore(to)) {
            return new InvalidPeriod(from, to);
        }
        var period = new Period(from, to);
        // One more than the page: if it arrives, there is a next page.
        List<OrderSummary> found = orders.findOrders(query.buyerId(), period, query.market(), query.after(),
                query.limit() + 1, query.withLines());
        if (found.size() <= query.limit()) {
            return new Listed(found, period, Optional.empty());
        }
        List<OrderSummary> page = found.subList(0, query.limit());
        return new Listed(page, period, Optional.of(page.getLast().position()));
    }
}
