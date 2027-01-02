package com.marketplace.order.adapters.out.persistence.query;

import com.marketplace.order.application.query.Amount;
import com.marketplace.order.application.query.OrderDetail;
import com.marketplace.order.application.query.OrderPosition;
import com.marketplace.order.application.query.OrderSummary;
import com.marketplace.order.application.query.Period;
import com.marketplace.order.application.query.port.OrderQueries;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.OrderId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reads orders with SQL (ADR 0009). Every statement filters by buyer. */
@Component
class JdbcOrderQueries implements OrderQueries {

    /** One row per line, with the data of the order repeated in each. */
    private static final String FIND_ORDER = """
            SELECT o.id, o.status, o.buyer_id, o.market, o.currency, o.seller_id, o.seller_country,
                   o.buyer_total_amount, o.buyer_total_currency, o.seller_total_amount, o.seller_total_currency,
                   o.created_at,
                   l.item_id, l.user_product_id, l.title, l.quantity,
                   l.local_unit_amount, l.local_currency, l.reference_unit_amount, l.reference_currency,
                   l.fx_from, l.fx_to, l.fx_rate, l.fx_as_of, l.fx_source,
                   l.warranty_type, l.warranty_value, l.warranty_unit
            FROM orders o
            JOIN order_lines l ON l.order_id = o.id
            WHERE o.id = :orderId AND o.buyer_id = :buyerId
            ORDER BY l.line_number
            """;

    private static final String FIND_ORDERS = """
            SELECT o.id, o.status, o.market, o.seller_id, o.created_at, o.buyer_total_amount, o.buyer_total_currency,
                   (SELECT count(*) FROM order_lines l WHERE l.order_id = o.id) AS line_count
            FROM orders o
            WHERE o.buyer_id = :buyerId AND o.created_at >= :from AND o.created_at < :to
            """;
    private static final String OF_MARKET = "  AND o.market = :market\n";
    private static final String AFTER_POSITION = "  AND (o.created_at, o.id) < (:afterCreatedAt, :afterId)\n";
    private static final String NEWEST_FIRST = "ORDER BY o.created_at DESC, o.id DESC LIMIT :maxOrders";

    /** The lines of a whole page at once. */
    private static final String FIND_LINES = """
            SELECT l.order_id, l.item_id, l.title, l.quantity, l.local_unit_amount, l.local_currency
            FROM order_lines l
            JOIN orders o ON o.id = l.order_id
            WHERE o.buyer_id = :buyerId AND l.order_id IN (:orderIds)
            ORDER BY l.order_id, l.line_number
            """;

    private final JdbcClient jdbc;

    JdbcOrderQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<OrderDetail> findOrder(OrderId orderId, BuyerId buyerId) {
        return jdbc.sql(FIND_ORDER)
                .param("orderId", orderId.value())
                .param("buyerId", buyerId.value())
                .query(JdbcOrderQueries::toOrder);
    }

    /** The filters only add fixed text to the statement. Their values always go as parameters. */
    @Override
    public List<OrderSummary> findOrders(BuyerId buyerId, Period period, Optional<CountryCode> market,
            Optional<OrderPosition> after, int maxOrders, boolean withLines) {
        String sql = FIND_ORDERS + (market.isPresent() ? OF_MARKET : "") + (after.isPresent() ? AFTER_POSITION : "")
                + NEWEST_FIRST;
        List<OrderSummary> orders = jdbc.sql(sql)
                .param("buyerId", buyerId.value())
                .param("from", period.from().atOffset(ZoneOffset.UTC))
                .param("to", period.to().atOffset(ZoneOffset.UTC))
                .param("market", market.map(CountryCode::value).orElse(null)) // ignored when the filter is not there
                .param("afterCreatedAt", after.map(last -> last.createdAt().atOffset(ZoneOffset.UTC)).orElse(null))
                .param("afterId", after.map(last -> last.orderId().value()).orElse(null))
                .param("maxOrders", maxOrders)
                .query((row, number) -> toSummary(row))
                .list();
        return withLines && !orders.isEmpty() ? addLines(orders, buyerId) : orders;
    }

    private List<OrderSummary> addLines(List<OrderSummary> orders, BuyerId buyerId) {
        Map<UUID, List<OrderSummary.Line>> lines = new HashMap<>();
        jdbc.sql(FIND_LINES)
                .param("buyerId", buyerId.value())
                .param("orderIds", orders.stream().map(order -> order.orderId().value()).toList())
                .query(row -> {
                    lines.computeIfAbsent(row.getObject("order_id", UUID.class), id -> new ArrayList<>())
                            .add(new OrderSummary.Line(row.getString("item_id"), row.getString("title"),
                                    row.getInt("quantity"), amount(row, "local_unit_amount", "local_currency")));
                });
        return orders.stream()
                .map(order -> order.withLines(lines.getOrDefault(order.orderId().value(), List.of())))
                .toList();
    }

    private static OrderSummary toSummary(ResultSet row) throws SQLException {
        return new OrderSummary(new OrderId(row.getObject("id", UUID.class)), row.getString("status"),
                new CountryCode(row.getString("market")), row.getString("seller_id"), instant(row, "created_at"),
                amount(row, "buyer_total_amount", "buyer_total_currency"), row.getInt("line_count"), Optional.empty());
    }

    private static Optional<OrderDetail> toOrder(ResultSet row) throws SQLException {
        if (!row.next()) {
            return Optional.empty();
        }
        Instant createdAt = instant(row, "created_at"); // before the lines, which move to the next rows
        return Optional.of(new OrderDetail(
                new OrderId(row.getObject("id", UUID.class)),
                row.getString("status"),
                new BuyerId(row.getString("buyer_id")),
                new CountryCode(row.getString("market")),
                currency(row, "currency"),
                row.getString("seller_id"),
                new CountryCode(row.getString("seller_country")),
                amount(row, "buyer_total_amount", "buyer_total_currency"),
                amount(row, "seller_total_amount", "seller_total_currency"),
                toLines(row),
                createdAt));
    }

    private static List<OrderDetail.Line> toLines(ResultSet row) throws SQLException {
        List<OrderDetail.Line> lines = new ArrayList<>();
        do {
            lines.add(toLine(row));
        } while (row.next());
        return List.copyOf(lines);
    }

    private static OrderDetail.Line toLine(ResultSet row) throws SQLException {
        return new OrderDetail.Line(
                row.getString("item_id"),
                row.getString("user_product_id"),
                row.getString("title"),
                row.getInt("quantity"),
                amount(row, "local_unit_amount", "local_currency"),
                amount(row, "reference_unit_amount", "reference_currency"),
                toFx(row),
                toWarranty(row));
    }

    // Constraints of the table: the columns of the rate are all present or all null, and so are those of the warranty.
    private static Optional<OrderDetail.Fx> toFx(ResultSet row) throws SQLException {
        if (row.getBigDecimal("fx_rate") == null) {
            return Optional.empty();
        }
        return Optional.of(new OrderDetail.Fx(currency(row, "fx_from"), currency(row, "fx_to"),
                row.getBigDecimal("fx_rate"), instant(row, "fx_as_of"), row.getString("fx_source")));
    }

    private static Optional<OrderDetail.Warranty> toWarranty(ResultSet row) throws SQLException {
        if (row.getString("warranty_type") == null) {
            return Optional.empty();
        }
        return Optional.of(new OrderDetail.Warranty(row.getString("warranty_type"), row.getInt("warranty_value"),
                row.getString("warranty_unit")));
    }

    private static Amount amount(ResultSet row, String amountColumn, String currencyColumn) throws SQLException {
        return new Amount(row.getBigDecimal(amountColumn), currency(row, currencyColumn));
    }

    private static Currency currency(ResultSet row, String column) throws SQLException {
        return Currency.getInstance(row.getString(column));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }
}
