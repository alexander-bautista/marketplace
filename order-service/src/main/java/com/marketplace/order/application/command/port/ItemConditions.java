package com.marketplace.order.application.command.port;

import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.ItemId;
import com.marketplace.order.domain.PriceSnapshot;
import com.marketplace.order.domain.SellerId;
import com.marketplace.order.domain.UserProductId;
import com.marketplace.order.domain.Warranty;
import java.util.Objects;
import java.util.Optional;

/** An item's commercial conditions in one market, as the catalog publishes them. */
public record ItemConditions(
        ItemId itemId,
        CountryCode market,
        UserProductId userProductId,
        SellerId sellerId,
        CountryCode sellerCountry,
        String title,
        PriceSnapshot price,
        Optional<Warranty> warranty) {

    public ItemConditions {
        Objects.requireNonNull(itemId, "itemId");
        Objects.requireNonNull(market, "market");
        Objects.requireNonNull(userProductId, "userProductId");
        Objects.requireNonNull(sellerId, "sellerId");
        Objects.requireNonNull(sellerCountry, "sellerCountry");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(price, "price");
        Objects.requireNonNull(warranty, "warranty");
    }
}
