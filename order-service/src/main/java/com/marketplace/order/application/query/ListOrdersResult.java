package com.marketplace.order.application.query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Every outcome of {@link ListOrdersUseCase} (ADR 0002). */
public sealed interface ListOrdersResult {

    /** The orders, newest first, the period that was used, and the last position when there are more orders. */
    record Listed(List<OrderSummary> orders, Period period, Optional<OrderPosition> next) implements ListOrdersResult {}

    /** The period does not start before its end. */
    record InvalidPeriod(Instant from, Instant to) implements ListOrdersResult {}
}
