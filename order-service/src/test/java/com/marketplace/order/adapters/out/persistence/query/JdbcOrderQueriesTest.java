package com.marketplace.order.adapters.out.persistence.query;

import static org.assertj.core.api.Assertions.assertThat;

import com.marketplace.order.TestcontainersConfiguration;
import com.marketplace.order.application.query.Amount;
import com.marketplace.order.application.query.OrderDetail;
import com.marketplace.order.application.query.OrderPosition;
import com.marketplace.order.application.query.OrderSummary;
import com.marketplace.order.application.query.Period;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.OrderId;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The SQL of the queries against Postgres with the real migrations. Each test rolls back its rows. */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfiguration.class, JdbcOrderQueries.class})
class JdbcOrderQueriesTest {

    static final Currency COP = Currency.getInstance("COP");
    static final Currency USD = Currency.getInstance("USD");
    static final BuyerId BUYER = new BuyerId("B-1");
    static final Period DECEMBER = new Period(Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2027-01-01T00:00:00Z"));

    @Autowired
    JdbcOrderQueries queries;

    @Autowired
    JdbcClient jdbc;

    final OrderId orderId = new OrderId(UUID.randomUUID());

    /** An order with two lines, inserted in the opposite order. The second has no rate and no warranty. */
    @BeforeEach
    void insertOrder() {
        insertOrder(orderId, "B-1", "CO", "2026-12-17T15:00:00.123456Z");
        jdbc.sql("""
                INSERT INTO order_lines (order_id, line_number, item_id, user_product_id, title, quantity,
                    local_unit_amount, local_currency, reference_unit_amount, reference_currency, fx_from, fx_to,
                    fx_rate, fx_as_of, fx_source, warranty_type, warranty_value, warranty_unit)
                VALUES (:id, 2, 'I-200', 'UP-2', 'Glass jar', 1, 20600, 'COP', 5, 'USD', NULL, NULL,
                        NULL, NULL, NULL, NULL, NULL, NULL),
                       (:id, 1, 'I-100', 'UP-1', 'Blender', 2, 41390, 'COP', 10, 'USD', 'USD', 'COP',
                        4139.5, '2026-12-17T14:00:00Z', 'pricing', 'SELLER', 12, 'MONTHS')
                """).param("id", orderId.value()).update();
    }

    void insertOrder(OrderId id, String buyer, String market, String createdAt) {
        jdbc.sql("""
                INSERT INTO orders (id, buyer_id, idempotency_key, request_fingerprint, seller_id, seller_country, market,
                    currency, status, buyer_total_amount, buyer_total_currency, seller_total_amount,
                    seller_total_currency, version, created_at, updated_at)
                VALUES (:id, :buyer, :key, 'f', 'S-1', 'CN', :market, 'COP', 'CREATED', 103380, 'COP', 25, 'USD', 0,
                    :createdAt, '2026-12-18T00:00:00Z')
                """).param("id", id.value()).param("buyer", buyer).param("key", id.toString()).param("market", market)
                .param("createdAt", OffsetDateTime.parse(createdAt)).update();
    }

    OrderId insertOrder(String buyer, String market, String createdAt) {
        var id = new OrderId(UUID.randomUUID());
        insertOrder(id, buyer, market, createdAt);
        return id;
    }

    List<OrderId> findIds(String buyer, String from, String to, String market, int maxOrders) {
        var period = new Period(OffsetDateTime.parse(from).toInstant(), OffsetDateTime.parse(to).toInstant());
        return queries.findOrders(new BuyerId(buyer), period, Optional.ofNullable(market).map(CountryCode::new),
                        Optional.empty(), maxOrders, false)
                .stream().map(OrderSummary::orderId).toList();
    }

    static Amount amount(String value, Currency currency) {
        return new Amount(new BigDecimal(value), currency);
    }

    @Test
    void readsTheOrderWithItsLinesInOrder() {
        var fx = new OrderDetail.Fx(USD, COP, new BigDecimal("4139.50"), Instant.parse("2026-12-17T14:00:00Z"), "pricing");
        var blender = new OrderDetail.Line("I-100", "UP-1", "Blender", 2, amount("41390.00", COP), amount("10.00", USD),
                Optional.of(fx), Optional.of(new OrderDetail.Warranty("SELLER", 12, "MONTHS")));
        var jar = new OrderDetail.Line("I-200", "UP-2", "Glass jar", 1, amount("20600.00", COP), amount("5.00", USD),
                Optional.empty(), Optional.empty());

        assertThat(queries.findOrder(orderId, BUYER)).contains(new OrderDetail(orderId, "CREATED", BUYER,
                new CountryCode("CO"), COP, "S-1", new CountryCode("CN"), amount("103380.00", COP), amount("25.00", USD),
                List.of(blender, jar), Instant.parse("2026-12-17T15:00:00.123456Z")));
    }

    @Test
    void findsNothingForAnotherBuyerOrAnUnknownId() {
        assertThat(queries.findOrder(orderId, new BuyerId("B-2"))).isEmpty();
        assertThat(queries.findOrder(new OrderId(UUID.randomUUID()), BUYER)).isEmpty();
    }

    /** Loading the aggregate would fail here: this is why the queries do not use it (ADR 0009). */
    @Test
    void readsAnOldOrderThatTheRulesOfTodayWouldReject() {
        jdbc.sql("UPDATE order_lines SET title = '' WHERE line_number = 1").update();
        jdbc.sql("UPDATE orders SET status = 'RETIRED_STATUS'").update();

        OrderDetail order = queries.findOrder(orderId, BUYER).orElseThrow();

        assertThat(order.status()).isEqualTo("RETIRED_STATUS");
        assertThat(order.lines().getFirst().title()).isEmpty();
    }

    @Test
    void listsTheDataOfEachOrder() {
        assertThat(queries.findOrders(BUYER, DECEMBER, Optional.empty(), Optional.empty(), 20, false)).containsExactly(
                new OrderSummary(orderId,
                "CREATED", new CountryCode("CO"), "S-1", Instant.parse("2026-12-17T15:00:00.123456Z"),
                amount("103380.00", COP), 2, Optional.empty()));
    }

    @Test
    void listsAWholeYearInTheTimeZoneOfTheBuyer() {
        insertOrder("B-9", "CO", "2024-12-31T23:59:59-05:00");
        var firstInstant = insertOrder("B-9", "CO", "2025-01-01T00:00:00-05:00");
        insertOrder("B-9", "CO", "2026-01-01T00:00:00-05:00");

        assertThat(findIds("B-9", "2025-01-01T00:00:00-05:00", "2026-01-01T00:00:00-05:00", null, 20))
                .containsExactly(firstInstant);
    }

    @Test
    void listsTheNewestOrdersOfTheBuyerByMarketUpToTheMaximum() {
        var oldest = insertOrder("B-9", "CO", "2025-01-01T00:00:00Z");
        var newest = insertOrder("B-9", "CO", "2025-03-01T00:00:00Z");
        var inBrazil = insertOrder("B-9", "BR", "2025-02-01T00:00:00Z");
        insertOrder("B-8", "CO", "2025-02-01T00:00:00Z");
        String from = "2025-01-01T00:00:00Z";
        String to = "2026-01-01T00:00:00Z";

        assertThat(findIds("B-9", from, to, null, 20)).containsExactly(newest, inBrazil, oldest);
        assertThat(findIds("B-9", from, to, "CO", 20)).containsExactly(newest, oldest);
        assertThat(findIds("B-9", from, to, null, 2)).containsExactly(newest, inBrazil);
    }

    /** SQL injection: the text of the caller is a value to compare, never part of the statement. */
    @Test
    void aBuyerWithSqlInsideIsOnlyABuyerThatDoesNotExist() {
        String malicious = "B-9' OR '1'='1";

        assertThat(queries.findOrder(orderId, new BuyerId(malicious))).isEmpty();
        assertThat(findIds(malicious, "2020-01-01T00:00:00Z", "2030-01-01T00:00:00Z", null, 20)).isEmpty();
    }

    @Test
    void eachPageContinuesAfterTheLastOrderEvenAtTheSameInstant() {
        var sameInstant = List.of(insertOrder("B-9", "CO", "2026-12-10T00:00:00Z"),
                insertOrder("B-9", "CO", "2026-12-10T00:00:00Z"), insertOrder("B-9", "CO", "2026-12-10T00:00:00Z"));
        var older = insertOrder("B-9", "CO", "2026-12-09T00:00:00Z");

        List<OrderId> read = new ArrayList<>();
        Optional<OrderPosition> after = Optional.empty();
        for (int page = 0; page < 4; page++) {
            var order = queries.findOrders(new BuyerId("B-9"), DECEMBER, Optional.of(new CountryCode("CO")), after, 1, false)
                    .getFirst();
            read.add(order.orderId());
            after = Optional.of(new OrderPosition(order.createdAt(), order.orderId()));
        }

        assertThat(read.subList(0, 3)).containsExactlyInAnyOrderElementsOf(sameInstant);
        assertThat(read.getLast()).isEqualTo(older);
        assertThat(queries.findOrders(new BuyerId("B-9"), DECEMBER, Optional.empty(), after, 1, false)).isEmpty();
    }

    @Test
    void readsTheLinesOfAWholePageWithOneMoreStatement() {
        var second = insertOrder("B-1", "CO", "2026-12-18T00:00:00Z");
        jdbc.sql("""
                INSERT INTO order_lines (order_id, line_number, item_id, user_product_id, title, quantity,
                    local_unit_amount, local_currency, reference_unit_amount, reference_currency)
                VALUES (?, 1, 'I-300', 'UP-3', 'Grinder', 3, 10.5, 'USD', 10.5, 'USD')
                """).param(second.value()).update();
        List<String> statements = new ArrayList<>();
        var counted = new JdbcOrderQueries(sql -> {
            statements.add(sql);
            return jdbc.sql(sql);
        });

        var orders = counted.findOrders(BUYER, DECEMBER, Optional.empty(), Optional.empty(), 20, true);

        assertThat(orders).extracting(order -> order.lines().orElseThrow()).containsExactly(
                List.of(new OrderSummary.Line("I-300", "Grinder", 3, amount("10.50", USD))),
                List.of(new OrderSummary.Line("I-100", "Blender", 2, amount("41390.00", COP)),
                        new OrderSummary.Line("I-200", "Glass jar", 1, amount("20600.00", COP))));
        assertThat(orders.getFirst().lines().orElseThrow().getFirst().total()).isEqualTo(amount("31.50", USD));
        assertThat(statements).hasSize(2);
        assertThat(counted.findOrders(new BuyerId("B-7"), DECEMBER, Optional.empty(), Optional.empty(), 20, true)).isEmpty();
    }
}
