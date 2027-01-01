package com.marketplace.order.application.query;

import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.OrderId;
import java.time.Instant;

/** Read model of one order in a list (ADR 0009). */
public record OrderSummary(OrderId orderId, String status, CountryCode market, String sellerId, Instant createdAt,
        Amount buyerTotal, int lineCount) {}
