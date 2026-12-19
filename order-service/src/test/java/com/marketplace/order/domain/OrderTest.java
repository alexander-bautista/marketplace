package com.marketplace.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderTest {

    private static final Currency COP = Currency.getInstance("COP");
    private static final Currency USD = Currency.getInstance("USD");
    private static final Currency EUR = Currency.getInstance("EUR");
    private static final Instant NOW = Instant.parse("2026-12-17T15:00:00Z");
    private static final Market CO = new Market(new CountryCode("CO"), COP);

    static OrderLine line(String itemId, int quantity, String local, String reference) {
        return line(itemId, quantity, Money.of(local, COP), Money.of(reference, USD));
    }

    static OrderLine line(String itemId, int quantity, Money local, Money reference) {
        Optional<ExchangeRate> fx = local.currency().equals(reference.currency())
                ? Optional.empty()
                : Optional.of(new ExchangeRate(reference.currency(), local.currency(), new BigDecimal("4139"), NOW, "pricing"));
        return new OrderLine(new ItemId(itemId), new UserProductId("UP-" + itemId), "Title " + itemId, quantity,
                new PriceSnapshot(local, reference, fx), Optional.empty());
    }

    private static Order create(List<OrderLine> lines) {
        return Order.create(new OrderId(UUID.randomUUID()), new BuyerId("B-1"), CO, new IdempotencyKey("K-1"),
                new SellerId("S-1"), new CountryCode("CN"), lines, NOW);
    }

    @Test
    void createsAnOrderInCreatedStatusWithComputedTotals() {
        Order order = create(List.of(line("I-100", 2, "41390", "10.00"), line("I-200", 1, "20600", "5.00")));

        assertThat(order.status()).isEqualTo(OrderStatus.CREATED);
        assertThat(order.buyerTotal()).isEqualTo(Money.of("103380", COP));
        assertThat(order.sellerTotal()).isEqualTo(Money.of("25.00", USD));
        assertThat(order.market()).isEqualTo(CO);
        assertThat(order.currency()).isEqualTo(COP);
        assertThat(order.sellerCountry()).isEqualTo(new CountryCode("CN"));
        assertThat(order.createdAt()).isEqualTo(NOW);
        assertThat(order.updatedAt()).isEqualTo(NOW);
        assertThat(order.version()).isZero();
    }

    @Test
    void linesAreAnImmutableCopy() {
        var lines = new java.util.ArrayList<>(List.of(line("I-100", 1, "41390", "10.00")));
        Order order = create(lines);
        lines.clear();

        assertThat(order.lines()).hasSize(1);
        assertThatThrownBy(() -> order.lines().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void requiresAtLeastOneLine() {
        assertThatThrownBy(() -> create(List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void requiresPositiveQuantity() {
        assertThatThrownBy(() -> line("I-100", 0, "41390", "10.00")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void requiresEachItemAtMostOnce() {
        assertThatThrownBy(() -> create(List.of(line("I-100", 1, "41390", "10.00"), line("I-100", 2, "41390", "10.00"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("I-100");
    }

    @Test
    void requiresLocalPricesInTheMarketCurrency() {
        OrderLine inUsd = line("I-100", 1, Money.of("10.50", USD), Money.of("10.00", USD));

        assertThatThrownBy(() -> create(List.of(inUsd))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void requiresOneReferenceCurrency() {
        OrderLine inEur = line("I-400", 1, Money.of("45000", COP), Money.of("10.00", EUR));

        assertThatThrownBy(() -> create(List.of(line("I-100", 1, "41390", "10.00"), inEur)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void restoredOrderKeepsStoredStateAndRecomputesTotals() {
        Order created = create(List.of(line("I-100", 2, "41390", "10.00")));

        Order restored = Order.restore(created.id(), created.buyerId(), created.market(), created.idempotencyKey(),
                created.sellerId(), created.sellerCountry(), created.lines(), created.status(), 3,
                created.createdAt(), NOW.plusSeconds(60));

        assertThat(restored.buyerTotal()).isEqualTo(created.buyerTotal());
        assertThat(restored.version()).isEqualTo(3);
        assertThat(restored.updatedAt()).isEqualTo(NOW.plusSeconds(60));
    }
}
