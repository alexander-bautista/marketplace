package com.marketplace.order.application.query;

import java.time.Instant;
import java.util.List;

/** Every outcome of {@link ListOrdersUseCase} (ADR 0002). */
public sealed interface ListOrdersResult {

    /** The orders, newest first, and the period that was used. */
    record Listed(List<OrderSummary> orders, Period period) implements ListOrdersResult {}

    /** The period does not start before its end. */
    record InvalidPeriod(Instant from, Instant to) implements ListOrdersResult {}
}
