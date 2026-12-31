package com.marketplace.order.application.query;

import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.OrderId;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Optional;

/** Read model of one order in full, as it was stored (ADR 0009). */
public record OrderDetail(
        OrderId orderId,
        String status,
        BuyerId buyerId,
        CountryCode market,
        Currency currency,
        String sellerId,
        CountryCode sellerCountry,
        Amount buyerTotal,
        Amount sellerTotal,
        List<Line> lines,
        Instant createdAt) {

    public record Line(String itemId, String userProductId, String title, int quantity, Amount localPrice,
            Amount referencePrice, Optional<Fx> fx, Optional<Warranty> warranty) {}

    public record Fx(Currency from, Currency to, BigDecimal rate, Instant asOf, String source) {

        private static final int MIN_DECIMALS = 2;

        public Fx {
            rate = Amount.withMinDecimals(rate, MIN_DECIMALS);
        }
    }

    public record Warranty(String type, int duration, String unit) {}
}
