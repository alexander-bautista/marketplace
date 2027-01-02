package com.marketplace.order.application.query;

import com.marketplace.order.domain.OrderId;
import java.time.Instant;

/** The place of an order in the list, which is sorted by creation time. The id breaks the tie. */
public record OrderPosition(Instant createdAt, OrderId orderId) {}
