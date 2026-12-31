package com.marketplace.order.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.marketplace.order.application.command.CreateOrderCommand;
import com.marketplace.order.application.command.CreateOrderResult;
import com.marketplace.order.application.command.CreateOrderUseCase;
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
import com.marketplace.order.domain.PriceSnapshot;
import com.marketplace.order.domain.SellerId;
import com.marketplace.order.domain.UserProductId;
import com.marketplace.order.domain.Warranty;
import com.marketplace.order.domain.WarrantyDuration;
import com.marketplace.order.domain.WarrantyType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(OrderController.class)
class OrderControllerTest {

    static final Currency COP = Currency.getInstance("COP");
    static final Currency USD = Currency.getInstance("USD");
    static final OrderId ORDER_ID = OrderId.of("6f1c2a54-7f0e-4a7b-9a51-1a2b3c4d5e6f");

    /** Stub of the use case: records the last command and answers with the configured result. */
    static final class StubUseCase implements CreateOrderUseCase {

        final AtomicReference<CreateOrderCommand> lastCommand = new AtomicReference<>();
        final AtomicReference<CreateOrderResult> answer = new AtomicReference<>();

        @Override
        public CreateOrderResult create(CreateOrderCommand command) {
            lastCommand.set(command);
            return answer.get();
        }
    }

    @TestConfiguration
    static class StubConfiguration {

        @Bean
        StubUseCase createOrderUseCase() {
            return new StubUseCase();
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    StubUseCase useCase;

    @BeforeEach
    void reset() {
        useCase.lastCommand.set(null);
        useCase.answer.set(new CreateOrderResult.Created(order()));
    }

    static Order order() {
        var fx = new ExchangeRate(USD, COP, new BigDecimal("4139.00"), Instant.parse("2026-12-17T14:00:00Z"), "pricing");
        var line = new OrderLine(new ItemId("I-100"), new UserProductId("UP-1"), "Blender X 110V", 2,
                new PriceSnapshot(Money.of("41390", COP), Money.of("10.00", USD), Optional.of(fx)),
                Optional.of(new Warranty(WarrantyType.SELLER, new WarrantyDuration(12, DurationUnit.MONTHS))));
        return Order.create(ORDER_ID, new BuyerId("B-1"), new Market(new CountryCode("CO"), COP),
                new IdempotencyKey("K-1"), new SellerId("S-1"), new CountryCode("CN"), List.of(line),
                Instant.parse("2026-12-17T15:00:00Z"));
    }

    static final String VALID_BODY = """
            {"market": "CO", "currency": "COP", "idempotencyKey": "K-1",
             "lines": [{"itemId": "I-100", "quantity": 2}, {"itemId": "I-200", "quantity": 1}]}
            """;

    ResultActions postOrder(String buyer, String body) throws Exception {
        var request = post("/orders").contentType(MediaType.APPLICATION_JSON).content(body);
        if (buyer != null) {
            request.header("X-Buyer-Id", buyer);
        }
        return mvc.perform(request);
    }

    @Test
    void passesTheRequestToTheUseCase() throws Exception {
        postOrder("B-1", VALID_BODY).andExpect(status().isCreated());

        CreateOrderCommand command = useCase.lastCommand.get();
        assertThat(command.buyerId()).isEqualTo(new BuyerId("B-1"));
        assertThat(command.market()).isEqualTo(new CountryCode("CO"));
        assertThat(command.currency()).isEqualTo(COP);
        assertThat(command.idempotencyKey()).isEqualTo(new IdempotencyKey("K-1"));
        assertThat(command.lines()).containsExactly(
                new CreateOrderCommand.Line(new ItemId("I-100"), 2), new CreateOrderCommand.Line(new ItemId("I-200"), 1));
    }

    @Test
    void everyBadRequestIsAProblemDetailWithTheInvalidRequestCode() throws Exception {
        List<ResultActions> badRequests = List.of(
                postOrder(null, VALID_BODY),
                postOrder(" ", VALID_BODY),
                postOrder("B-1", VALID_BODY.replace("\"COP\"", "\"XYZ\"")),
                postOrder("B-1", VALID_BODY.replace("\"CO\"", "\"co\"")),
                postOrder("B-1", "{ not json"));
        for (ResultActions response : badRequests) {
            response.andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.title").value("Malformed request"))
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.detail").isNotEmpty());
        }
        assertThat(useCase.lastCommand.get()).isNull();
    }

    @Test
    void missingBuyerHeaderIsABadRequest() throws Exception {
        postOrder(null, VALID_BODY).andExpect(status().isBadRequest());
        assertThat(useCase.lastCommand.get()).isNull();
    }

    @Test
    void blankBuyerHeaderIsABadRequest() throws Exception {
        postOrder(" ", VALID_BODY).andExpect(status().isBadRequest());
        assertThat(useCase.lastCommand.get()).isNull();
    }

    @Test
    void requestWithoutLinesIsABadRequest() throws Exception {
        postOrder("B-1", """
                {"market": "CO", "currency": "COP", "idempotencyKey": "K-1", "lines": []}
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("lines"));
        assertThat(useCase.lastCommand.get()).isNull();
    }

    @Test
    void nonPositiveQuantityIsABadRequestNamingTheLine() throws Exception {
        postOrder("B-1", """
                {"market": "CO", "currency": "COP", "idempotencyKey": "K-1",
                 "lines": [{"itemId": "I-100", "quantity": 1}, {"itemId": "I-200", "quantity": 0}]}
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("lines[1].quantity"));
        assertThat(useCase.lastCommand.get()).isNull();
    }

    @Test
    void repeatedItemIsABadRequestNamingTheItem() throws Exception {
        postOrder("B-1", """
                {"market": "CO", "currency": "COP", "idempotencyKey": "K-1",
                 "lines": [{"itemId": "I-100", "quantity": 1}, {"itemId": "I-100", "quantity": 2}]}
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("I-100")));
        assertThat(useCase.lastCommand.get()).isNull();
    }

    @Test
    void unknownCurrencyIsABadRequest() throws Exception {
        postOrder("B-1", VALID_BODY.replace("\"COP\"", "\"XYZ\"")).andExpect(status().isBadRequest());
        assertThat(useCase.lastCommand.get()).isNull();
    }

    @Test
    void malformedMarketIsABadRequest() throws Exception {
        postOrder("B-1", VALID_BODY.replace("\"CO\"", "\"co\"")).andExpect(status().isBadRequest());
        assertThat(useCase.lastCommand.get()).isNull();
    }

    @Test
    void missingIdempotencyKeyIsABadRequest() throws Exception {
        postOrder("B-1", VALID_BODY.replace("\"idempotencyKey\": \"K-1\",", "")).andExpect(status().isBadRequest());
        assertThat(useCase.lastCommand.get()).isNull();
    }

    @Test
    void createdOrderIsReturnedWith201() throws Exception {
        postOrder("B-1", VALID_BODY)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/orders/" + ORDER_ID))
                .andExpect(jsonPath("$.orderId").value(ORDER_ID.toString()))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.market").value("CO"))
                .andExpect(jsonPath("$.currency").value("COP"))
                .andExpect(jsonPath("$.sellerId").value("S-1"))
                .andExpect(jsonPath("$.sellerCountry").value("CN"))
                .andExpect(jsonPath("$.buyerTotal.amount").value("82780.00"))
                .andExpect(jsonPath("$.buyerTotal.currency").value("COP"))
                .andExpect(jsonPath("$.sellerTotal.amount").value("20.00"))
                .andExpect(jsonPath("$.sellerTotal.currency").value("USD"))
                .andExpect(jsonPath("$.lines[0].itemId").value("I-100"))
                .andExpect(jsonPath("$.lines[0].userProductId").value("UP-1"))
                .andExpect(jsonPath("$.lines[0].unitPrice.local.amount").value("41390.00"))
                .andExpect(jsonPath("$.lines[0].unitPrice.reference.amount").value("10.00"))
                .andExpect(jsonPath("$.lines[0].unitPrice.fx.rate").value("4139.00"))
                .andExpect(jsonPath("$.lines[0].warranty.type").value("SELLER"))
                .andExpect(jsonPath("$.lines[0].warranty.duration.value").value(12))
                .andExpect(jsonPath("$.lines[0].warranty.duration.unit").value("MONTHS"));
    }

    @Test
    void alreadyCreatedOrderIsReturnedWith200() throws Exception {
        useCase.answer.set(new CreateOrderResult.AlreadyCreated(order()));

        postOrder("B-1", VALID_BODY).andExpect(status().isOk())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.orderId").value(ORDER_ID.toString()));
    }

    @Test
    void reusedIdempotencyKeyIsAConflict() throws Exception {
        useCase.answer.set(new CreateOrderResult.IdempotencyKeyReused(new IdempotencyKey("K-1")));

        postOrder("B-1", VALID_BODY).andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"))
                .andExpect(jsonPath("$.idempotencyKey").value("K-1"));
    }

    @Test
    void unsupportedMarketIsUnprocessable() throws Exception {
        useCase.answer.set(new CreateOrderResult.MarketNotSupported(new CountryCode("JP")));

        postOrder("B-1", VALID_BODY).andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MARKET_NOT_SUPPORTED"))
                .andExpect(jsonPath("$.market").value("JP"));
    }

    @Test
    void currencyNotMatchingMarketIsUnprocessable() throws Exception {
        useCase.answer.set(new CreateOrderResult.CurrencyDoesNotMatchMarket(new CountryCode("CO"), COP, USD));

        postOrder("B-1", VALID_BODY).andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CURRENCY_DOES_NOT_MATCH_MARKET"))
                .andExpect(jsonPath("$.market").value("CO"))
                .andExpect(jsonPath("$.expectedCurrency").value("COP"))
                .andExpect(jsonPath("$.requestedCurrency").value("USD"));
    }

    @Test
    void unavailableItemsAreUnprocessable() throws Exception {
        useCase.answer.set(new CreateOrderResult.ItemsNotAvailable(
                List.of(new ItemId("I-100"), new ItemId("I-404")), new CountryCode("BR")));

        postOrder("B-1", VALID_BODY).andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("ITEMS_NOT_AVAILABLE"))
                .andExpect(jsonPath("$.itemIds[0]").value("I-100"))
                .andExpect(jsonPath("$.itemIds[1]").value("I-404"))
                .andExpect(jsonPath("$.market").value("BR"));
    }

    @Test
    void multipleSellersAreUnprocessable() throws Exception {
        useCase.answer.set(new CreateOrderResult.MultipleSellers(Set.of(new SellerId("S-2"), new SellerId("S-1"))));

        postOrder("B-1", VALID_BODY).andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MULTIPLE_SELLERS"))
                .andExpect(jsonPath("$.sellerIds[0]").value("S-1"))
                .andExpect(jsonPath("$.sellerIds[1]").value("S-2"));
    }

    @Test
    void mixedReferenceCurrenciesAreUnprocessable() throws Exception {
        useCase.answer.set(new CreateOrderResult.ReferenceCurrencyMismatch(Set.of(USD, Currency.getInstance("EUR"))));

        postOrder("B-1", VALID_BODY).andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("REFERENCE_CURRENCY_MISMATCH"))
                .andExpect(jsonPath("$.currencies[0]").value("EUR"))
                .andExpect(jsonPath("$.currencies[1]").value("USD"));
    }
}
