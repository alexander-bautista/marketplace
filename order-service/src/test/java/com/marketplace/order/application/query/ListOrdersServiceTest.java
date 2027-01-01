package com.marketplace.order.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import com.marketplace.order.application.query.ListOrdersResult.InvalidPeriod;
import com.marketplace.order.application.query.ListOrdersResult.Listed;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.OrderId;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ListOrdersServiceTest {

    static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    static final BuyerId BUYER = new BuyerId("B-1");
    static final Optional<CountryCode> CO = Optional.of(new CountryCode("CO"));
    static final OrderSummary ORDER = new OrderSummary(new OrderId(UUID.randomUUID()), "CREATED", CO.get(), "S-1",
            NOW.minusSeconds(60), new Amount(BigDecimal.TEN, Currency.getInstance("COP")), 2, Optional.empty());
    static final OrderPosition POSITION = new OrderPosition(ORDER.createdAt(), ORDER.orderId());

    final FakeOrderQueries queries = new FakeOrderQueries(List.of(), List.of(ORDER));
    final ListOrdersService service = new ListOrdersService(queries, Clock.fixed(NOW, ZoneOffset.UTC));

    ListOrdersResult list(String from, String to) {
        return service.list(new ListOrdersQuery(BUYER, Optional.ofNullable(from).map(Instant::parse),
                Optional.ofNullable(to).map(Instant::parse), CO, Optional.empty(), 20, false));
    }

    static Listed listed(String from, String to) {
        return new Listed(List.of(ORDER), new Period(Instant.parse(from), Instant.parse(to)), Optional.empty());
    }

    @Test
    void withoutAPeriodListsTheLastThreeMonths() {
        assertThat(list(null, null)).isEqualTo(listed("2026-09-29T15:00:00Z", "2026-12-29T15:00:00Z"));
    }

    @Test
    void withOnlyTheEndStartsThreeCalendarMonthsBefore() {
        assertThat(list(null, "2025-07-01T00:00:00Z")).isEqualTo(listed("2025-04-01T00:00:00Z", "2025-07-01T00:00:00Z"));
        assertThat(list(null, "2025-05-31T00:00:00Z")).isEqualTo(listed("2025-02-28T00:00:00Z", "2025-05-31T00:00:00Z"));
    }

    @Test
    void withOnlyTheStartEndsNow() {
        assertThat(list("2025-01-01T00:00:00Z", null)).isEqualTo(listed("2025-01-01T00:00:00Z", "2026-12-29T15:00:00Z"));
    }

    @Test
    void asksForWhatTheBuyerWantsAndOneOrderMore() {
        var from = Instant.parse("2025-01-01T00:00:00Z");
        var to = Instant.parse("2026-01-01T00:00:00Z");
        var query = new ListOrdersQuery(BUYER, Optional.of(from), Optional.of(to), CO, Optional.of(POSITION), 7, true);

        service.list(query);

        assertThat(queries.asked).isEqualTo(new ListOrdersQuery(BUYER, Optional.of(from), Optional.of(to), CO,
                Optional.of(POSITION), 8, true));
    }

    @Test
    void aPeriodMustStartBeforeItEnds() {
        assertThat(list("2025-07-01T00:00:00Z", "2025-07-01T00:00:00Z")).isInstanceOf(InvalidPeriod.class);
        assertThat(list("2027-01-01T00:00:00Z", null))
                .isEqualTo(new InvalidPeriod(Instant.parse("2027-01-01T00:00:00Z"), NOW));
        assertThat(queries.asked).isNull();
    }

    @Test
    void thereIsANextPageOnlyWhenAnotherOrderArrives() {
        var older = new OrderSummary(new OrderId(UUID.randomUUID()), "CREATED", CO.get(), "S-1",
                NOW.minusSeconds(120), ORDER.buyerTotal(), 1, Optional.empty());
        var twoOrders = new ListOrdersService(new FakeOrderQueries(List.of(), List.of(ORDER, older)),
                Clock.fixed(NOW, ZoneOffset.UTC));
        var period = new Period(NOW.minusSeconds(3600), NOW);

        assertThat(twoOrders.list(page(period, 1)))
                .isEqualTo(new Listed(List.of(ORDER), period, Optional.of(POSITION)));
        assertThat(twoOrders.list(page(period, 2)))
                .isEqualTo(new Listed(List.of(ORDER, older), period, Optional.empty()));
    }

    static ListOrdersQuery page(Period period, int limit) {
        return new ListOrdersQuery(BUYER, Optional.of(period.from()), Optional.of(period.to()), Optional.empty(),
                Optional.empty(), limit, false);
    }
}
