package com.marketplace.order.application.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marketplace.order.application.command.CreateOrderResult.AlreadyCreated;
import com.marketplace.order.application.command.CreateOrderResult.Created;
import com.marketplace.order.application.command.CreateOrderResult.IdempotencyKeyReused;
import com.marketplace.order.application.command.CreateOrderResult.CurrencyDoesNotMatchMarket;
import com.marketplace.order.application.command.CreateOrderResult.ItemsNotAvailable;
import com.marketplace.order.application.command.CreateOrderResult.MarketNotSupported;
import com.marketplace.order.application.command.CreateOrderResult.MultipleSellers;
import com.marketplace.order.application.command.CreateOrderResult.ReferenceCurrencyMismatch;
import com.marketplace.order.application.command.port.ItemConditions;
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
import com.marketplace.order.domain.OrderStatus;
import com.marketplace.order.domain.PriceSnapshot;
import com.marketplace.order.domain.SellerId;
import com.marketplace.order.domain.UserProductId;
import com.marketplace.order.domain.Warranty;
import com.marketplace.order.domain.WarrantyDuration;
import com.marketplace.order.domain.WarrantyType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreateOrderServiceTest {

    static final Currency COP = Currency.getInstance("COP");
    static final Currency USD = Currency.getInstance("USD");
    static final Currency EUR = Currency.getInstance("EUR");
    static final CountryCode CO = new CountryCode("CO");
    static final CountryCode CN = new CountryCode("CN");
    static final Instant NOW = Instant.parse("2026-12-17T15:00:00Z");
    static final OrderId ORDER_ID = new OrderId(UUID.fromString("00000000-0000-0000-0000-000000000001"));

    final Fakes.FakeItemCatalog itemCatalog = new Fakes.FakeItemCatalog();
    final Fakes.FakeMarketCatalog marketCatalog = new Fakes.FakeMarketCatalog();
    final Fakes.FakeOrderRepository orderRepository = new Fakes.FakeOrderRepository();
    CreateOrderService service;

    @BeforeEach
    void setUp() {
        marketCatalog.with(new Market(CO, COP));
        itemCatalog.offer(item("I-100", "CO", "S-1", "41390", COP, "10.00", USD, Optional.of(sellerWarranty12Months())))
                .offer(item("I-200", "CO", "S-1", "20600", COP, "5.00", USD, Optional.empty()));
        service = new CreateOrderService(itemCatalog, marketCatalog, orderRepository, Clock.fixed(NOW, ZoneOffset.UTC), () -> ORDER_ID);
    }

    static Warranty sellerWarranty12Months() {
        return new Warranty(WarrantyType.SELLER, new WarrantyDuration(12, DurationUnit.MONTHS));
    }

    static ItemConditions item(String itemId, String market, String seller, String local, Currency localCurrency,
            String reference, Currency referenceCurrency, Optional<Warranty> warranty) {
        Optional<ExchangeRate> fx = localCurrency.equals(referenceCurrency)
                ? Optional.empty()
                : Optional.of(new ExchangeRate(referenceCurrency, localCurrency, new BigDecimal("4139.00"),
                        NOW.minusSeconds(3600), "pricing"));
        return new ItemConditions(new ItemId(itemId), new CountryCode(market), new UserProductId("UP-" + itemId),
                new SellerId(seller), CN, "Title " + itemId,
                new PriceSnapshot(Money.of(local, localCurrency), Money.of(reference, referenceCurrency), fx),
                warranty);
    }

    static CreateOrderCommand command(String buyer, String market, String currency, String key,
            CreateOrderCommand.Line... lines) {
        return new CreateOrderCommand(new BuyerId(buyer), new CountryCode(market), Currency.getInstance(currency),
                new IdempotencyKey(key), List.of(lines));
    }

    static CreateOrderCommand.Line line(String itemId, int quantity) {
        return new CreateOrderCommand.Line(new ItemId(itemId), quantity);
    }

    @Test
    void createsAnOrderWithSnapshotAndTotals() {
        CreateOrderResult result = service.create(command("B-1", "CO", "COP", "K-1", line("I-100", 2), line("I-200", 1)));

        assertThat(result).isInstanceOf(Created.class);
        Order order = ((Created) result).order();
        assertThat(order.id()).isEqualTo(ORDER_ID);
        assertThat(order.status()).isEqualTo(OrderStatus.CREATED);
        assertThat(order.buyerId()).isEqualTo(new BuyerId("B-1"));
        assertThat(order.sellerId()).isEqualTo(new SellerId("S-1"));
        assertThat(order.sellerCountry()).isEqualTo(CN);
        assertThat(order.market().code()).isEqualTo(CO);
        assertThat(order.createdAt()).isEqualTo(NOW);
        assertThat(order.buyerTotal()).isEqualTo(Money.of("103380", COP));
        assertThat(order.sellerTotal()).isEqualTo(Money.of("25.00", USD));

        OrderLine first = order.lines().getFirst();
        assertThat(first.userProductId()).isEqualTo(new UserProductId("UP-I-100"));
        assertThat(first.unitPrice().local()).isEqualTo(Money.of("41390", COP));
        assertThat(first.unitPrice().reference()).isEqualTo(Money.of("10.00", USD));
        assertThat(first.unitPrice().fx()).hasValueSatisfying(fx -> assertThat(fx.rate()).isEqualByComparingTo("4139.00"));
        assertThat(first.warranty()).contains(sellerWarranty12Months());
        assertThat(order.lines().get(1).warranty()).isEmpty();

        assertThat(orderRepository.inserted()).containsExactly(order);
    }

    @Test
    void rejectsAMarketWhereTheMarketplaceDoesNotOperate() {
        CreateOrderResult result = service.create(command("B-1", "JP", "JPY", "K-1", line("I-100", 1)));

        assertThat(result).isEqualTo(new MarketNotSupported(new CountryCode("JP")));
        assertThat(orderRepository.inserted()).isEmpty();
    }

    @Test
    void rejectsACurrencyThatIsNotTheMarketCurrency() {
        CreateOrderResult result = service.create(command("B-1", "CO", "USD", "K-1", line("I-100", 1)));

        assertThat(result).isEqualTo(new CurrencyDoesNotMatchMarket(CO, COP, USD));
        assertThat(orderRepository.inserted()).isEmpty();
    }

    @Test
    void marketsSharingACurrencyUseTheirOwnConditions() {
        CountryCode pa = new CountryCode("PA");
        marketCatalog.with(new Market(pa, USD)).with(new Market(new CountryCode("EC"), USD));
        itemCatalog.offer(item("I-100", "PA", "S-1", "10.50", USD, "10.00", USD, Optional.empty()))
                .offer(item("I-100", "EC", "S-1", "11.00", USD, "10.00", USD, Optional.empty()));

        CreateOrderResult result = service.create(command("B-1", "PA", "USD", "K-1", line("I-100", 1)));

        assertThat(result).isInstanceOf(Created.class);
        Order order = ((Created) result).order();
        assertThat(order.market().code()).isEqualTo(pa);
        assertThat(order.buyerTotal()).isEqualTo(Money.of("10.50", USD));
    }

    @Test
    void rejectsAnItemNotOfferedInTheMarket() {
        marketCatalog.with(new Market(new CountryCode("BR"), Currency.getInstance("BRL")));

        CreateOrderResult result = service.create(command("B-1", "BR", "BRL", "K-1", line("I-100", 1)));

        assertThat(result).isEqualTo(new ItemsNotAvailable(List.of(new ItemId("I-100")), new CountryCode("BR")));
        assertThat(orderRepository.inserted()).isEmpty();
    }

    @Test
    void reportsEveryUnavailableItemTogether() {
        CreateOrderResult result = service.create(
                command("B-1", "CO", "COP", "K-1", line("I-404", 1), line("I-100", 1), line("I-405", 2)));

        assertThat(result).isEqualTo(new ItemsNotAvailable(List.of(new ItemId("I-404"), new ItemId("I-405")), CO));
        assertThat(orderRepository.inserted()).isEmpty();
    }

    @Test
    void conditionsFromAnotherMarketAreATechnicalFailure() {
        itemCatalog.answerWith(new ItemId("I-200"), CO,
                item("I-200", "PA", "S-1", "5.20", USD, "5.00", USD, Optional.empty()));

        assertThatThrownBy(() -> service.create(command("B-1", "CO", "COP", "K-1", line("I-200", 1))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("I-200")
                .hasMessageContaining("PA");
        assertThat(orderRepository.inserted()).isEmpty();
    }

    @Test
    void rejectsItemsFromDifferentSellers() {
        itemCatalog.offer(item("I-300", "CO", "S-2", "50000", COP, "12.00", USD, Optional.empty()));

        CreateOrderResult result = service.create(command("B-1", "CO", "COP", "K-1", line("I-100", 1), line("I-300", 1)));

        assertThat(result).isEqualTo(new MultipleSellers(Set.of(new SellerId("S-1"), new SellerId("S-2"))));
        assertThat(orderRepository.inserted()).isEmpty();
    }

    @Test
    void rejectsLinesWithDifferentReferenceCurrencies() {
        itemCatalog.offer(item("I-400", "CO", "S-1", "45000", COP, "10.00", EUR, Optional.empty()));

        CreateOrderResult result = service.create(command("B-1", "CO", "COP", "K-1", line("I-100", 1), line("I-400", 1)));

        assertThat(result).isEqualTo(new ReferenceCurrencyMismatch(Set.of(USD, EUR)));
        assertThat(orderRepository.inserted()).isEmpty();
    }

    @Test
    void retryWithTheSameContentReturnsTheExistingOrder() {
        CreateOrderCommand request = command("B-1", "CO", "COP", "K-1", line("I-100", 2));
        Order created = ((Created) service.create(request)).order();

        itemCatalog.offer(item("I-100", "CO", "S-1", "42000", COP, "10.00", USD, Optional.empty()));
        CreateOrderResult retry = service.create(command("B-1", "CO", "COP", "K-1", line("I-100", 2)));

        assertThat(retry).isEqualTo(new AlreadyCreated(created));
        assertThat(orderRepository.inserted()).hasSize(1);
    }

    @Test
    void sameKeyWithDifferentContentIsRejected() {
        service.create(command("B-1", "CO", "COP", "K-1", line("I-100", 2)));

        CreateOrderResult result = service.create(command("B-1", "CO", "COP", "K-1", line("I-100", 3)));

        assertThat(result).isEqualTo(new IdempotencyKeyReused(new IdempotencyKey("K-1")));
        assertThat(orderRepository.inserted()).hasSize(1);
    }

    @Test
    void sameKeyFromAnotherBuyerCreatesAnotherOrder() {
        service = new CreateOrderService(itemCatalog, marketCatalog, orderRepository, Clock.fixed(NOW, ZoneOffset.UTC),
                () -> new OrderId(UUID.randomUUID()));
        service.create(command("B-1", "CO", "COP", "K-1", line("I-100", 2)));

        CreateOrderResult result = service.create(command("B-2", "CO", "COP", "K-1", line("I-100", 2)));

        assertThat(result).isInstanceOf(Created.class);
        assertThat(((Created) result).order().buyerId()).isEqualTo(new BuyerId("B-2"));
        assertThat(orderRepository.inserted()).hasSize(2);
    }

    @Test
    void losingAConcurrentInsertAnswersWithTheWinningOrder() {
        CreateOrderCommand request = command("B-1", "CO", "COP", "K-1", line("I-100", 2));
        Order winner = Order.create(new OrderId(UUID.randomUUID()), new BuyerId("B-1"), new Market(CO, COP),
                new IdempotencyKey("K-1"), new SellerId("S-1"), CN,
                List.of(new OrderLine(new ItemId("I-100"), new UserProductId("UP-I-100"), "Title I-100", 2,
                        itemCatalog.find(new ItemId("I-100"), CO).orElseThrow().price(), Optional.empty())),
                NOW);
        orderRepository.loseNextInsertTo(new StoredOrder(winner, RequestFingerprint.of(request)));

        CreateOrderResult result = service.create(request);

        assertThat(result).isEqualTo(new AlreadyCreated(winner));
    }

    @Test
    void losingAConcurrentInsertWithOtherContentReportsTheReusedKey() {
        CreateOrderCommand winnerRequest = command("B-1", "CO", "COP", "K-1", line("I-200", 1));
        Order winner = Order.create(new OrderId(UUID.randomUUID()), new BuyerId("B-1"), new Market(CO, COP),
                new IdempotencyKey("K-1"), new SellerId("S-1"), CN,
                List.of(new OrderLine(new ItemId("I-200"), new UserProductId("UP-I-200"), "Title I-200", 1,
                        itemCatalog.find(new ItemId("I-200"), CO).orElseThrow().price(), Optional.empty())),
                NOW);
        orderRepository.loseNextInsertTo(new StoredOrder(winner, RequestFingerprint.of(winnerRequest)));

        CreateOrderResult result = service.create(command("B-1", "CO", "COP", "K-1", line("I-100", 2)));

        assertThat(result).isEqualTo(new IdempotencyKeyReused(new IdempotencyKey("K-1")));
    }
}
