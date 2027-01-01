package com.marketplace.order.application.query;

import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import java.time.Instant;
import java.util.Optional;

/** What a buyer asks for. Without a market, the orders of every market. Without a position, the first page. */
public record ListOrdersQuery(BuyerId buyerId, Optional<Instant> from, Optional<Instant> to,
        Optional<CountryCode> market, Optional<OrderPosition> after, int limit, boolean withLines) {}
