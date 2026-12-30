package com.marketplace.order.adapters.out.persistence.command;

import static org.assertj.core.api.Assertions.assertThat;

import com.marketplace.order.TestcontainersConfiguration;
import com.marketplace.order.application.command.RequestFingerprint;
import com.marketplace.order.application.command.port.StoredOrder;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.DurationUnit;
import com.marketplace.order.domain.ExchangeRate;
import com.marketplace.order.domain.IdempotencyKey;
import com.marketplace.order.domain.ItemId;
import com.marketplace.order.domain.Market;
import com.marketplace.order.domain.Money;
import com.marketplace.order.domain.Order;
import com.marketplace.order.domain.OrderId;
import com.marketplace.order.domain.OrderLine;
import com.marketplace.order.domain.PriceSnapshot;
import com.marketplace.order.domain.SellerId;
import com.marketplace.order.domain.UserProductId;
import com.marketplace.order.domain.Warranty;
import com.marketplace.order.domain.WarrantyDuration;
import com.marketplace.order.domain.WarrantyType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfiguration.class, OrderPersistenceAdapter.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderPersistenceAdapterTest {

    static final Currency COP = Currency.getInstance("COP");
    static final Currency USD = Currency.getInstance("USD");
    static final Instant NOW = Instant.parse("2026-12-17T15:00:00Z");
    static final String FINGERPRINT = "a".repeat(64);

    @Autowired
    OrderPersistenceAdapter adapter;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM order_lines");
        jdbc.update("DELETE FROM orders");
    }

    static Order order(String buyer, String key) {
        var fx = new ExchangeRate(USD, COP, new BigDecimal("4139.0000000000"), NOW.minus(1, ChronoUnit.HOURS), "pricing");
        var withFxAndWarranty = new OrderLine(new ItemId("I-100"), new UserProductId("UP-1"), "Blender 110V", 2,
                new PriceSnapshot(Money.of("41390", COP), Money.of("10.00", USD), Optional.of(fx)),
                Optional.of(new Warranty(WarrantyType.SELLER, new WarrantyDuration(12, DurationUnit.MONTHS))));
        var withoutWarranty = new OrderLine(new ItemId("I-200"), new UserProductId("UP-2"), "Glass", 1,
                new PriceSnapshot(Money.of("20600", COP), Money.of("5.00", USD), Optional.of(fx)), Optional.empty());
        return Order.create(new OrderId(UUID.randomUUID()), new BuyerId(buyer), new Market(new CountryCode("CO"), COP),
                new IdempotencyKey(key), new SellerId("S-1"), new CountryCode("CN"),
                List.of(withFxAndWarranty, withoutWarranty), NOW);
    }

    @Test
    void roundTripsAnOrderWithItsSnapshot() {
        Order order = order("B-1", "K-1");

        assertThat(adapter.insert(order, new RequestFingerprint(FINGERPRINT))).isTrue();
        StoredOrder stored = adapter.findByIdempotencyKey(new BuyerId("B-1"), new IdempotencyKey("K-1")).orElseThrow();

        Order loaded = stored.order();
        assertThat(stored.fingerprint()).isEqualTo(new RequestFingerprint(FINGERPRINT));
        assertThat(loaded.id()).isEqualTo(order.id());
        assertThat(loaded.market()).isEqualTo(order.market());
        assertThat(loaded.sellerCountry()).isEqualTo(new CountryCode("CN"));
        assertThat(loaded.lines()).isEqualTo(order.lines());
        assertThat(loaded.buyerTotal()).isEqualTo(Money.of("103380", COP));
        assertThat(loaded.sellerTotal()).isEqualTo(Money.of("25.00", USD));
        assertThat(loaded.createdAt()).isEqualTo(NOW);
        assertThat(loaded.version()).isZero();
    }

    @Test
    void roundTripsARateBelowOneWithItsPrecision() {
        var copToUsd = new ExchangeRate(COP, USD, new BigDecimal("0.000242"), NOW, "pricing");
        var line = new OrderLine(new ItemId("I-500"), new UserProductId("UP-5"), "Coffee", 1,
                new PriceSnapshot(Money.of("10.02", USD), Money.of("41390", COP), Optional.of(copToUsd)),
                Optional.empty());
        Order order = Order.create(new OrderId(UUID.randomUUID()), new BuyerId("B-1"),
                new Market(new CountryCode("PA"), USD), new IdempotencyKey("K-RATE"), new SellerId("S-2"),
                new CountryCode("CO"), List.of(line), NOW);

        adapter.insert(order, new RequestFingerprint(FINGERPRINT));

        Order loaded = adapter.findByIdempotencyKey(new BuyerId("B-1"), new IdempotencyKey("K-RATE")).orElseThrow()
                .order();
        assertThat(loaded.lines().getFirst().unitPrice().fx()).contains(copToUsd);
        assertThat(loaded.lines().getFirst().unitPrice().fx().orElseThrow().rate()).hasToString("0.000242");
    }

    @Test
    void roundTripsALineWithoutExchangeRate() {
        var line = new OrderLine(new ItemId("I-100"), new UserProductId("UP-1"), "Blender", 1,
                new PriceSnapshot(Money.of("10.50", USD), Money.of("10.00", USD), Optional.empty()), Optional.empty());
        Order order = Order.create(new OrderId(UUID.randomUUID()), new BuyerId("B-1"),
                new Market(new CountryCode("PA"), USD), new IdempotencyKey("K-PA"), new SellerId("S-1"),
                new CountryCode("CO"), List.of(line), NOW);

        adapter.insert(order, new RequestFingerprint(FINGERPRINT));

        assertThat(adapter.findByIdempotencyKey(new BuyerId("B-1"), new IdempotencyKey("K-PA")).orElseThrow()
                .order().lines()).containsExactly(line);
    }

    @Test
    void findsNothingForAnUnknownKey() {
        assertThat(adapter.findByIdempotencyKey(new BuyerId("B-1"), new IdempotencyKey("nope"))).isEmpty();
    }

    @Test
    void secondInsertWithTheSameBuyerAndKeyIsRefused() {
        assertThat(adapter.insert(order("B-1", "K-1"), new RequestFingerprint(FINGERPRINT))).isTrue();

        assertThat(adapter.insert(order("B-1", "K-1"), new RequestFingerprint(FINGERPRINT))).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orders", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM order_lines", Integer.class)).isEqualTo(2);
    }

    @Test
    void sameKeyFromAnotherBuyerIsAccepted() {
        assertThat(adapter.insert(order("B-1", "K-1"), new RequestFingerprint(FINGERPRINT))).isTrue();

        assertThat(adapter.insert(order("B-2", "K-1"), new RequestFingerprint(FINGERPRINT))).isTrue();
    }

    @Test
    void concurrentInsertsWithTheSameKeyLeaveOneOrder() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> insert = () -> {
            start.await();
            return adapter.insert(order("B-1", "K-1"), new RequestFingerprint(FINGERPRINT));
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(insert);
            var second = executor.submit(insert);
            start.countDown();

            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orders", Integer.class)).isEqualTo(1);
    }
}
