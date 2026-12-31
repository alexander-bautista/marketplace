package com.marketplace.order.application.command;

import com.marketplace.order.application.command.port.ItemCatalog;
import com.marketplace.order.application.command.port.ItemConditions;
import com.marketplace.order.application.command.port.MarketCatalog;
import com.marketplace.order.application.command.port.OrderRepository;
import com.marketplace.order.application.command.port.StoredOrder;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.IdempotencyKey;
import com.marketplace.order.domain.ItemId;
import com.marketplace.order.domain.Market;
import com.marketplace.order.domain.Order;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** In-memory test doubles of the application's outbound ports. */
final class Fakes {

    private Fakes() {}

    static final class FakeItemCatalog implements ItemCatalog {

        private final Map<String, ItemConditions> conditions = new HashMap<>();
        private final Map<String, ItemConditions> overrides = new HashMap<>();

        FakeItemCatalog offer(ItemConditions item) {
            conditions.put(key(item.itemId(), item.market()), item);
            return this;
        }

        /** Makes the catalog answer a lookup with conditions of another market, as a faulty adapter would. */
        FakeItemCatalog answerWith(ItemId itemId, CountryCode market, ItemConditions wrong) {
            overrides.put(key(itemId, market), wrong);
            return this;
        }

        @Override
        public Optional<ItemConditions> find(ItemId itemId, CountryCode market) {
            String key = key(itemId, market);
            return Optional.ofNullable(overrides.getOrDefault(key, conditions.get(key)));
        }

        private static String key(ItemId itemId, CountryCode market) {
            return itemId.value() + "@" + market.value();
        }
    }

    static final class FakeMarketCatalog implements MarketCatalog {

        private final Map<CountryCode, Market> markets = new HashMap<>();

        FakeMarketCatalog with(Market market) {
            markets.put(market.code(), market);
            return this;
        }

        @Override
        public Optional<Market> find(CountryCode code) {
            return Optional.ofNullable(markets.get(code));
        }
    }

    static final class FakeOrderRepository implements OrderRepository {

        private final Map<String, StoredOrder> byKey = new HashMap<>();
        private final List<Order> inserted = new ArrayList<>();
        private StoredOrder concurrentWinner;

        /** The next insert loses a race against this already-stored order with the same key. */
        void loseNextInsertTo(StoredOrder winner) {
            this.concurrentWinner = winner;
        }

        void store(StoredOrder stored) {
            byKey.put(key(stored.order().buyerId(), stored.order().idempotencyKey()), stored);
        }

        List<Order> inserted() {
            return inserted;
        }

        @Override
        public Optional<StoredOrder> findByIdempotencyKey(BuyerId buyerId, IdempotencyKey key) {
            return Optional.ofNullable(byKey.get(key(buyerId, key)));
        }

        @Override
        public boolean insert(Order order, RequestFingerprint fingerprint) {
            if (concurrentWinner != null) {
                store(concurrentWinner);
                concurrentWinner = null;
            }
            String key = key(order.buyerId(), order.idempotencyKey());
            if (byKey.containsKey(key)) {
                return false;
            }
            byKey.put(key, new StoredOrder(order, fingerprint));
            inserted.add(order);
            return true;
        }

        private static String key(BuyerId buyerId, IdempotencyKey key) {
            return buyerId.value() + "#" + key.value();
        }
    }
}
