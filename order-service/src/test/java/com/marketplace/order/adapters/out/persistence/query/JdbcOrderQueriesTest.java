package com.marketplace.order.adapters.out.persistence.query;

import static org.assertj.core.api.Assertions.assertThat;

import com.marketplace.order.TestcontainersConfiguration;
import com.marketplace.order.application.query.Amount;
import com.marketplace.order.application.query.OrderDetail;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.OrderId;
import java.math.BigDecimal;
import java.time.Instant;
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

    @Autowired
    JdbcOrderQueries queries;

    @Autowired
    JdbcClient jdbc;

    final OrderId orderId = new OrderId(UUID.randomUUID());

    /** An order with two lines, inserted in the opposite order. The second has no rate and no warranty. */
    @BeforeEach
    void insertOrder() {
        jdbc.sql("""
                INSERT INTO orders (id, buyer_id, idempotency_key, request_fingerprint, seller_id, seller_country, market,
                    currency, status, buyer_total_amount, buyer_total_currency, seller_total_amount,
                    seller_total_currency, version, created_at, updated_at)
                VALUES (?, 'B-1', 'K-1', 'f', 'S-1', 'CN', 'CO', 'COP', 'CREATED', 103380, 'COP', 25, 'USD', 0,
                    '2026-12-17T15:00:00.123456Z', '2026-12-18T00:00:00Z')
                """).param(orderId.value()).update();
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
}
