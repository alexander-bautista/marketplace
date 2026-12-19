package com.marketplace.order.domain;

import java.util.Objects;
import java.util.Optional;

/**
 * One line of an order: an item and quantity, with the item's commercial conditions in the order's
 * market copied at purchase time.
 */
public record OrderLine(
        ItemId itemId,
        UserProductId userProductId,
        String title,
        int quantity,
        PriceSnapshot unitPrice,
        Optional<Warranty> warranty) {

    public OrderLine {
        Objects.requireNonNull(itemId, "itemId");
        Objects.requireNonNull(userProductId, "userProductId");
        Objects.requireNonNull(unitPrice, "unitPrice");
        Objects.requireNonNull(warranty, "warranty");
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title must not be blank");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive: " + quantity);
        }
    }

    public Money localTotal() {
        return unitPrice.local().times(quantity);
    }

    public Money referenceTotal() {
        return unitPrice.reference().times(quantity);
    }
}
