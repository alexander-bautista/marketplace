package com.marketplace.order.domain;

import java.time.Instant;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * An order of one buyer to one seller in one market. Totals are always computed from the lines: the
 * buyer total in the market currency and the seller total in the lines' reference currency.
 */
public final class Order {

    private final OrderId id;
    private final BuyerId buyerId;
    private final Market market;
    private final IdempotencyKey idempotencyKey;
    private final SellerId sellerId;
    private final CountryCode sellerCountry;
    private final List<OrderLine> lines;
    private final OrderStatus status;
    private final long version;
    private final Instant createdAt;
    private final Instant updatedAt;
    private final Money buyerTotal;
    private final Money sellerTotal;

    private Order(OrderId id, BuyerId buyerId, Market market, IdempotencyKey idempotencyKey, SellerId sellerId,
            CountryCode sellerCountry, List<OrderLine> lines, OrderStatus status, long version, Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.buyerId = Objects.requireNonNull(buyerId, "buyerId");
        this.market = Objects.requireNonNull(market, "market");
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        this.sellerId = Objects.requireNonNull(sellerId, "sellerId");
        this.sellerCountry = Objects.requireNonNull(sellerCountry, "sellerCountry");
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        this.version = version;
        this.lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
        checkLines(this.lines, market.currency());
        this.buyerTotal = this.lines.stream().map(OrderLine::localTotal)
                .reduce(Money.zero(market.currency()), Money::plus);
        Currency referenceCurrency = this.lines.getFirst().unitPrice().reference().currency();
        this.sellerTotal = this.lines.stream().map(OrderLine::referenceTotal)
                .reduce(Money.zero(referenceCurrency), Money::plus);
    }

    /** Creates a new order in {@link OrderStatus#CREATED}. */
    public static Order create(OrderId id, BuyerId buyerId, Market market, IdempotencyKey idempotencyKey,
            SellerId sellerId, CountryCode sellerCountry, List<OrderLine> lines, Instant now) {
        return new Order(id, buyerId, market, idempotencyKey, sellerId, sellerCountry, lines, OrderStatus.CREATED,
                0, now, now);
    }

    /** Rebuilds a stored order. Invariants are checked again and totals recomputed from the lines. */
    public static Order restore(OrderId id, BuyerId buyerId, Market market, IdempotencyKey idempotencyKey,
            SellerId sellerId, CountryCode sellerCountry, List<OrderLine> lines, OrderStatus status, long version,
            Instant createdAt, Instant updatedAt) {
        return new Order(id, buyerId, market, idempotencyKey, sellerId, sellerCountry, lines, status, version,
                createdAt, updatedAt);
    }

    private static void checkLines(List<OrderLine> lines, Currency marketCurrency) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("an order needs at least one line");
        }
        Set<ItemId> seen = new HashSet<>();
        for (OrderLine line : lines) {
            if (!seen.add(line.itemId())) {
                throw new IllegalArgumentException("item " + line.itemId() + " appears in more than one line");
            }
            Currency local = line.unitPrice().local().currency();
            if (!local.equals(marketCurrency)) {
                throw new IllegalArgumentException("line " + line.itemId() + " is priced in " + local
                        + " but the market currency is " + marketCurrency);
            }
        }
        Set<Currency> references = lines.stream()
                .map(line -> line.unitPrice().reference().currency())
                .collect(Collectors.toSet());
        if (references.size() > 1) {
            throw new IllegalArgumentException("lines must share one reference currency: " + references);
        }
    }

    public OrderId id() {
        return id;
    }

    public BuyerId buyerId() {
        return buyerId;
    }

    public Market market() {
        return market;
    }

    public Currency currency() {
        return market.currency();
    }

    public IdempotencyKey idempotencyKey() {
        return idempotencyKey;
    }

    public SellerId sellerId() {
        return sellerId;
    }

    public CountryCode sellerCountry() {
        return sellerCountry;
    }

    public List<OrderLine> lines() {
        return lines;
    }

    public OrderStatus status() {
        return status;
    }

    public long version() {
        return version;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Money buyerTotal() {
        return buyerTotal;
    }

    public Money sellerTotal() {
        return sellerTotal;
    }
}
