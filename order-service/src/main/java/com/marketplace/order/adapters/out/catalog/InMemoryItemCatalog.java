package com.marketplace.order.adapters.out.catalog;

import com.marketplace.order.application.command.port.ItemCatalog;
import com.marketplace.order.application.command.port.ItemConditions;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.DurationUnit;
import com.marketplace.order.domain.ExchangeRate;
import com.marketplace.order.domain.ItemId;
import com.marketplace.order.domain.Money;
import com.marketplace.order.domain.PriceSnapshot;
import com.marketplace.order.domain.SellerId;
import com.marketplace.order.domain.UserProductId;
import com.marketplace.order.domain.Warranty;
import com.marketplace.order.domain.WarrantyDuration;
import com.marketplace.order.domain.WarrantyType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Seed catalog until the catalog and pricing services exist. The same item id is offered in several
 * markets with different conditions. The data covers every scenario of the order-creation spec:
 *
 * <ul>
 *   <li>{@code I-100}: seller {@code S-1} located in CN; offered in CO (COP, rate from USD), PA and EC (USD); not in BR.
 *   <li>{@code I-200}: seller {@code S-1}; CO only; no warranty.
 *   <li>{@code I-300}: seller {@code S-2} located in CO; CO only.
 *   <li>{@code I-400}: seller {@code S-1}; CO only; reference price in EUR.
 * </ul>
 */
@Component
class InMemoryItemCatalog implements ItemCatalog {

    private static final Currency COP = Currency.getInstance("COP");
    private static final Currency USD = Currency.getInstance("USD");
    private static final Currency EUR = Currency.getInstance("EUR");
    private static final Instant PRICED_AT = Instant.parse("2026-12-17T14:00:00Z");
    private static final String SOURCE = "seed-pricing";

    private static final Map<String, ItemConditions> ITEMS = List.of(
                    item("I-100", "CO", "UP-1", "S-1", "CN", "Blender X 110V",
                            price("41390", COP, "10.00", USD, "4139.00"), warranty(WarrantyType.SELLER, 12, DurationUnit.MONTHS)),
                    item("I-100", "PA", "UP-1", "S-1", "CN", "Blender X 110V",
                            price("10.50", USD, "10.00", USD, null), warranty(WarrantyType.SELLER, 6, DurationUnit.MONTHS)),
                    item("I-100", "EC", "UP-1", "S-1", "CN", "Blender X 110V",
                            price("11.00", USD, "10.00", USD, null), warranty(WarrantyType.SELLER, 6, DurationUnit.MONTHS)),
                    item("I-200", "CO", "UP-2", "S-1", "CN", "Glass jar",
                            price("20600", COP, "5.00", USD, "4120.00"), Optional.empty()),
                    item("I-300", "CO", "UP-3", "S-2", "CO", "Coffee grinder",
                            price("50000", COP, "12.00", USD, "4166.67"), warranty(WarrantyType.FACTORY, 3, DurationUnit.YEARS)),
                    item("I-400", "CO", "UP-4", "S-1", "CN", "Espresso cups",
                            price("45000", COP, "10.00", EUR, "4500.00"), warranty(WarrantyType.SELLER, 120, DurationUnit.DAYS)))
            .stream()
            .collect(Collectors.toUnmodifiableMap(item -> key(item.itemId(), item.market()), item -> item));

    private static ItemConditions item(String itemId, String market, String userProductId, String sellerId,
            String sellerCountry, String title, PriceSnapshot price, Optional<Warranty> warranty) {
        return new ItemConditions(new ItemId(itemId), new CountryCode(market), new UserProductId(userProductId),
                new SellerId(sellerId), new CountryCode(sellerCountry), title, price, warranty);
    }

    private static PriceSnapshot price(String local, Currency localCurrency, String reference,
            Currency referenceCurrency, String rate) {
        Optional<ExchangeRate> fx = Optional.ofNullable(rate)
                .map(value -> new ExchangeRate(referenceCurrency, localCurrency, new BigDecimal(value), PRICED_AT, SOURCE));
        return new PriceSnapshot(Money.of(local, localCurrency), Money.of(reference, referenceCurrency), fx);
    }

    private static Optional<Warranty> warranty(WarrantyType type, int value, DurationUnit unit) {
        return Optional.of(new Warranty(type, new WarrantyDuration(value, unit)));
    }

    private static String key(ItemId itemId, CountryCode market) {
        return itemId.value() + "@" + market.value();
    }

    @Override
    public Optional<ItemConditions> find(ItemId itemId, CountryCode market) {
        return Optional.ofNullable(ITEMS.get(key(itemId, market)));
    }
}
