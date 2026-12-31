package com.marketplace.order.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.marketplace.order.application.query.Amount;
import com.marketplace.order.application.query.GetOrderResult;
import com.marketplace.order.application.query.GetOrderUseCase;
import com.marketplace.order.application.query.OrderDetail;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.OrderId;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(OrderQueryController.class)
class OrderQueryControllerTest {

    static final Currency COP = Currency.getInstance("COP");
    static final Currency USD = Currency.getInstance("USD");
    static final OrderId ORDER_ID = OrderId.of("6f1c2a54-7f0e-4a7b-9a51-1a2b3c4d5e6f");
    static final BuyerId BUYER = new BuyerId("B-1");

    /** Stub of the use case: records who asked for what, and answers with the configured result. */
    static final class StubUseCase implements GetOrderUseCase {

        OrderId orderId;
        BuyerId buyerId;
        GetOrderResult answer;

        @Override
        public GetOrderResult get(OrderId orderId, BuyerId buyerId) {
            this.orderId = orderId;
            this.buyerId = buyerId;
            return answer;
        }
    }

    @TestConfiguration
    static class StubConfiguration {

        @Bean
        StubUseCase getOrderUseCase() {
            return new StubUseCase();
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    StubUseCase useCase;

    @BeforeEach
    void reset() {
        useCase.orderId = null;
        useCase.buyerId = null;
        useCase.answer = new GetOrderResult.Found(order());
    }

    static Amount amount(String value, Currency currency) {
        return new Amount(new BigDecimal(value), currency);
    }

    static OrderDetail order() {
        var fx = new OrderDetail.Fx(USD, COP, new BigDecimal("4139"), Instant.parse("2026-12-17T14:00:00Z"), "pricing");
        var line = new OrderDetail.Line("I-100", "UP-1", "Blender", 2, amount("41390", COP), amount("10", USD),
                Optional.of(fx), Optional.of(new OrderDetail.Warranty("SELLER", 12, "MONTHS")));
        return new OrderDetail(ORDER_ID, "CREATED", BUYER, new CountryCode("CO"), COP, "S-1", new CountryCode("CN"),
                amount("82780", COP), amount("20", USD), List.of(line),
                Instant.parse("2026-12-17T15:00:00Z"));
    }

    ResultActions getOrder(String id, String buyer) throws Exception {
        var request = get("/orders/{id}", id);
        return mvc.perform(buyer == null ? request : request.header("X-Buyer-Id", buyer));
    }

    static void isInvalidRequest(ResultActions response, String inDetail) throws Exception {
        response.andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.detail").value(containsString(inDetail)));
    }

    @Test
    void returnsTheOrderInFull() throws Exception {
        getOrder(ORDER_ID.toString(), "B-1").andExpect(status().isOk()).andExpect(content().json("""
                {"orderId": "6f1c2a54-7f0e-4a7b-9a51-1a2b3c4d5e6f", "status": "CREATED", "buyerId": "B-1",
                 "market": "CO", "currency": "COP", "sellerId": "S-1", "sellerCountry": "CN",
                 "buyerTotal": {"amount": "82780.00", "currency": "COP"},
                 "sellerTotal": {"amount": "20.00", "currency": "USD"},
                 "createdAt": "2026-12-17T15:00:00Z",
                 "lines": [
                   {"itemId": "I-100", "userProductId": "UP-1", "title": "Blender", "quantity": 2,
                    "unitPrice": {
                      "local": {"amount": "41390.00", "currency": "COP"},
                      "reference": {"amount": "10.00", "currency": "USD"},
                      "fx": {"from": "USD", "to": "COP", "rate": "4139.00", "asOf": "2026-12-17T14:00:00Z",
                             "source": "pricing"}},
                    "warranty": {"type": "SELLER", "duration": {"value": 12, "unit": "MONTHS"}}}]}
                """, JsonCompareMode.STRICT));

        assertThat(useCase.orderId).isEqualTo(ORDER_ID);
        assertThat(useCase.buyerId).isEqualTo(BUYER);
    }

    @Test
    void anOrderThatIsNotFoundIsA404() throws Exception {
        useCase.answer = new GetOrderResult.NotFound(ORDER_ID);

        getOrder(ORDER_ID.toString(), "B-1").andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Order not found"))
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"))
                .andExpect(jsonPath("$.orderId").value(ORDER_ID.toString()));
    }

    @Test
    void aMalformedIdIsABadRequest() throws Exception {
        isInvalidRequest(getOrder("abc", "B-1"), "orderId");
        assertThat(useCase.orderId).isNull();
    }

    @Test
    void aMissingOrBlankBuyerIsABadRequest() throws Exception {
        isInvalidRequest(getOrder(ORDER_ID.toString(), null), "X-Buyer-Id");
        isInvalidRequest(getOrder(ORDER_ID.toString(), " "), "X-Buyer-Id");
        assertThat(useCase.orderId).isNull();
    }
}
