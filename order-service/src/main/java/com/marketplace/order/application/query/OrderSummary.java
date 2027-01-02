package com.marketplace.order.application.query;

import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.OrderId;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Read model of one order in a list (ADR 0009). The lines are there only when the query asks for them. */
public record OrderSummary(OrderId orderId, String status, CountryCode market, String sellerId, Instant createdAt,
        Amount buyerTotal, int lineCount, Optional<List<Line>> lines) {

    public record Line(String itemId, String title, int quantity, Amount unitPrice) {

        public Amount total() {
            return new Amount(unitPrice.value().multiply(BigDecimal.valueOf(quantity)), unitPrice.currency());
        }
    }

    public OrderSummary withLines(List<Line> lines) {
        return new OrderSummary(orderId, status, market, sellerId, createdAt, buyerTotal, lineCount, Optional.of(lines));
    }

    OrderPosition position() {
        return new OrderPosition(createdAt, orderId);
    }
}
