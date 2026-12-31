package com.marketplace.order.application.command;

import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.IdempotencyKey;
import com.marketplace.order.domain.ItemId;
import com.marketplace.order.domain.Order;
import com.marketplace.order.domain.SellerId;
import java.util.Currency;
import java.util.List;
import java.util.Set;

/** Every business outcome of {@link CreateOrderUseCase} (ADR 0002). */
public sealed interface CreateOrderResult {

    record Created(Order order) implements CreateOrderResult {}

    record AlreadyCreated(Order order) implements CreateOrderResult {}

    record IdempotencyKeyReused(IdempotencyKey key) implements CreateOrderResult {}

    record MarketNotSupported(CountryCode market) implements CreateOrderResult {}

    record CurrencyDoesNotMatchMarket(CountryCode market, Currency expected, Currency requested)
            implements CreateOrderResult {}

    record ItemsNotAvailable(List<ItemId> itemIds, CountryCode market) implements CreateOrderResult {}

    record MultipleSellers(Set<SellerId> sellerIds) implements CreateOrderResult {}

    record ReferenceCurrencyMismatch(Set<Currency> currencies) implements CreateOrderResult {}
}
