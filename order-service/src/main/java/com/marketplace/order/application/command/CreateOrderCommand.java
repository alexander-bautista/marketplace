package com.marketplace.order.application.command;

import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.IdempotencyKey;
import com.marketplace.order.domain.ItemId;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Input of {@link CreateOrderUseCase}. Its shape is validated by the inbound adapter beforehand. */
public record CreateOrderCommand(
        BuyerId buyerId, CountryCode market, Currency currency, IdempotencyKey idempotencyKey, List<Line> lines) {

    public record Line(ItemId itemId, int quantity) {

        public Line {
            Objects.requireNonNull(itemId, "itemId");
            if (quantity <= 0) {
                throw new IllegalArgumentException("quantity must be positive: " + quantity);
            }
        }
    }

    public CreateOrderCommand {
        Objects.requireNonNull(buyerId, "buyerId");
        Objects.requireNonNull(market, "market");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("an order needs at least one line");
        }
        Set<ItemId> items = new HashSet<>();
        for (Line line : lines) {
            if (!items.add(line.itemId())) {
                throw new IllegalArgumentException("item " + line.itemId() + " appears in more than one line");
            }
        }
    }
}
