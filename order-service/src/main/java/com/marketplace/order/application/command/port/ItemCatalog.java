package com.marketplace.order.application.command.port;

import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.ItemId;
import java.util.Optional;

/** Outbound port to the catalog: an item's conditions in a market. */
public interface ItemCatalog {

    /** Empty when the item does not exist or is not offered in the market. */
    Optional<ItemConditions> find(ItemId itemId, CountryCode market);
}
