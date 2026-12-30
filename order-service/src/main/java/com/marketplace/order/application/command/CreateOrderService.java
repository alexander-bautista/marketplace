package com.marketplace.order.application.command;

import com.marketplace.order.application.command.port.ItemCatalog;
import com.marketplace.order.application.command.port.ItemConditions;
import com.marketplace.order.application.command.port.MarketCatalog;
import com.marketplace.order.application.command.port.OrderRepository;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.ItemId;
import com.marketplace.order.domain.Market;
import com.marketplace.order.domain.Order;
import com.marketplace.order.domain.OrderId;
import com.marketplace.order.domain.OrderLine;
import com.marketplace.order.domain.SellerId;
import java.time.Clock;
import java.util.Currency;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** Creates an order from items offered in one market, copying their commercial conditions. */
public final class CreateOrderService implements CreateOrderUseCase {

    private final ItemCatalog itemCatalog;
    private final MarketCatalog marketCatalog;
    private final OrderRepository orderRepository;
    private final Clock clock;
    private final Supplier<OrderId> orderIdGenerator;

    public CreateOrderService(ItemCatalog itemCatalog, MarketCatalog marketCatalog, OrderRepository orderRepository,
            Clock clock, Supplier<OrderId> orderIdGenerator) {
        this.itemCatalog = Objects.requireNonNull(itemCatalog, "itemCatalog");
        this.marketCatalog = Objects.requireNonNull(marketCatalog, "marketCatalog");
        this.orderRepository = Objects.requireNonNull(orderRepository, "orderRepository");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.orderIdGenerator = Objects.requireNonNull(orderIdGenerator, "orderIdGenerator");
    }

    @Override
    public CreateOrderResult create(CreateOrderCommand command) {
        RequestFingerprint fingerprint = RequestFingerprint.of(command);
        Optional<CreateOrderResult> previousResult = previousOutcome(command, fingerprint);
        if (previousResult.isPresent()) {
            return previousResult.get();
        }
        Optional<Market> foundMarket = marketCatalog.find(command.market());
        if (foundMarket.isEmpty()) {
            return new CreateOrderResult.MarketNotSupported(command.market());
        }
        Market market = foundMarket.get();
        if (!market.currency().equals(command.currency())) {
            return new CreateOrderResult.CurrencyDoesNotMatchMarket(market.code(), market.currency(),
                    command.currency());
        }
        List<ItemConditions> itemConditions = new ArrayList<>();
        List<ItemId> unavailableItemIds = new ArrayList<>();
        for (CreateOrderCommand.Line line : command.lines()) {
            itemCatalog.find(line.itemId(), market.code()).ifPresentOrElse(
                    conditions -> itemConditions.add(checkedMarket(conditions, line.itemId(), market.code())),
                    () -> unavailableItemIds.add(line.itemId()));
        }
        if (!unavailableItemIds.isEmpty()) {
            return new CreateOrderResult.ItemsNotAvailable(List.copyOf(unavailableItemIds), market.code());
        }
        Set<SellerId> sellerIds = itemConditions.stream().map(ItemConditions::sellerId).collect(Collectors.toSet());
        if (sellerIds.size() > 1) {
            return new CreateOrderResult.MultipleSellers(Set.copyOf(sellerIds));
        }
        Set<Currency> referenceCurrencies = itemConditions.stream()
                .map(conditions -> conditions.price().reference().currency())
                .collect(Collectors.toSet());
        if (referenceCurrencies.size() > 1) {
            return new CreateOrderResult.ReferenceCurrencyMismatch(Set.copyOf(referenceCurrencies));
        }
        List<OrderLine> orderLines = new ArrayList<>();
        for (int i = 0; i < itemConditions.size(); i++) {
            ItemConditions conditions = itemConditions.get(i);
            orderLines.add(new OrderLine(conditions.itemId(), conditions.userProductId(), conditions.title(),
                    command.lines().get(i).quantity(), conditions.price(), conditions.warranty()));
        }
        ItemConditions firstItemConditions = itemConditions.getFirst();
        Order order = Order.create(orderIdGenerator.get(), command.buyerId(), market, command.idempotencyKey(),
                firstItemConditions.sellerId(), firstItemConditions.sellerCountry(), orderLines, clock.instant());
        if (orderRepository.insert(order, fingerprint)) {
            return new CreateOrderResult.Created(order);
        }
        return previousOutcome(command, fingerprint).orElseThrow(() -> new IllegalStateException(
                "insert reported idempotency key " + command.idempotencyKey() + " of buyer " + command.buyerId()
                        + " as taken, but no stored order was found"));
    }

    /** Answers a retry, or a reused key, from the order already stored for the buyer and key. */
    private Optional<CreateOrderResult> previousOutcome(CreateOrderCommand command, RequestFingerprint fingerprint) {
        return orderRepository.findByIdempotencyKey(command.buyerId(), command.idempotencyKey())
                .map(storedOrder -> storedOrder.fingerprint().equals(fingerprint)
                        ? new CreateOrderResult.AlreadyCreated(storedOrder.order())
                        : new CreateOrderResult.IdempotencyKeyReused(command.idempotencyKey()));
    }

    /** A catalog answering with another item or market is a faulty adapter, not a business outcome. */
    private static ItemConditions checkedMarket(ItemConditions conditions, ItemId requestedItemId,
            CountryCode requestedMarket) {
        if (!conditions.market().equals(requestedMarket) || !conditions.itemId().equals(requestedItemId)) {
            throw new IllegalStateException("catalog returned conditions of item " + conditions.itemId()
                    + " in market " + conditions.market() + " for item " + requestedItemId + " in market " + requestedMarket);
        }
        return conditions;
    }
}
