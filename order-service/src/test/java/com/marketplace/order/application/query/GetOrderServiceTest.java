package com.marketplace.order.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import com.marketplace.order.application.query.GetOrderResult.Found;
import com.marketplace.order.application.query.GetOrderResult.NotFound;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.OrderId;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetOrderServiceTest {

    static final Currency COP = Currency.getInstance("COP");
    static final BuyerId BUYER = new BuyerId("B-1");
    static final OrderId ORDER_ID = new OrderId(UUID.randomUUID());
    static final OrderDetail ORDER = new OrderDetail(ORDER_ID, "CREATED", BUYER, new CountryCode("CO"), COP, "S-1",
            new CountryCode("CN"), new Amount(BigDecimal.TEN, COP), new Amount(BigDecimal.ONE, COP), List.of(),
            Instant.EPOCH);

    final GetOrderService service = new GetOrderService((orderId, buyerId) ->
            orderId.equals(ORDER_ID) && buyerId.equals(BUYER) ? Optional.of(ORDER) : Optional.empty());

    @Test
    void returnsTheOrderOfTheBuyer() {
        assertThat(service.get(ORDER_ID, BUYER)).isEqualTo(new Found(ORDER));
    }

    @Test
    void anOrderThatTheBuyerCannotSeeIsNotFound() {
        assertThat(service.get(ORDER_ID, new BuyerId("B-2"))).isEqualTo(new NotFound(ORDER_ID));
    }
}
