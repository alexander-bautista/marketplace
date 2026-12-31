package com.marketplace.order.adapters.in.web;

import com.marketplace.order.application.command.CreateOrderCommand;
import com.marketplace.order.application.command.CreateOrderResult;
import com.marketplace.order.application.command.CreateOrderUseCase;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.IdempotencyKey;
import com.marketplace.order.domain.ItemId;
import com.marketplace.order.domain.SellerId;
import jakarta.validation.Valid;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/orders")
class OrderController {

    /** Temporary buyer identification until authentication exists. */
    static final String BUYER_HEADER = "X-Buyer-Id";

    private final CreateOrderUseCase createOrder;

    OrderController(CreateOrderUseCase createOrder) {
        this.createOrder = createOrder;
    }

    @PostMapping
    ResponseEntity<?> create(@RequestHeader(BUYER_HEADER) String buyerId, @Valid @RequestBody CreateOrderRequest request) {
        CreateOrderResult result = createOrder.create(toCommand(buyerId, request));
        // Exhaustive on purpose (ADR 0002): a new outcome does not compile until it is mapped here.
        return switch (result) {
            case CreateOrderResult.Created created ->
                    ResponseEntity.status(HttpStatus.CREATED).body(OrderResponse.of(created.order()));
            case CreateOrderResult.AlreadyCreated existing -> ResponseEntity.ok(OrderResponse.of(existing.order()));
            case CreateOrderResult.IdempotencyKeyReused reused -> problem(HttpStatus.CONFLICT,
                    "IDEMPOTENCY_KEY_REUSED", "Idempotency key " + reused.key() + " was already used with other content",
                    Map.of("idempotencyKey", reused.key().value()));
            case CreateOrderResult.MarketNotSupported unsupported -> problem(HttpStatus.UNPROCESSABLE_CONTENT,
                    "MARKET_NOT_SUPPORTED", "The marketplace does not operate in market " + unsupported.market(),
                    Map.of("market", unsupported.market().value()));
            case CreateOrderResult.CurrencyDoesNotMatchMarket mismatch -> problem(HttpStatus.UNPROCESSABLE_CONTENT,
                    "CURRENCY_DOES_NOT_MATCH_MARKET", "Market " + mismatch.market() + " uses "
                            + mismatch.expected().getCurrencyCode() + ", not " + mismatch.requested().getCurrencyCode(),
                    Map.of("market", mismatch.market().value(),
                            "expectedCurrency", mismatch.expected().getCurrencyCode(),
                            "requestedCurrency", mismatch.requested().getCurrencyCode()));
            case CreateOrderResult.ItemsNotAvailable missing -> problem(HttpStatus.UNPROCESSABLE_CONTENT,
                    "ITEMS_NOT_AVAILABLE", "Items not available in market " + missing.market(),
                    Map.of("itemIds", missing.itemIds().stream().map(ItemId::value).toList(),
                            "market", missing.market().value()));
            case CreateOrderResult.MultipleSellers sellers -> problem(HttpStatus.UNPROCESSABLE_CONTENT,
                    "MULTIPLE_SELLERS", "An order can contain items of one seller only",
                    Map.of("sellerIds", sellers.sellerIds().stream().map(SellerId::value).sorted().toList()));
            case CreateOrderResult.ReferenceCurrencyMismatch currencies -> problem(HttpStatus.UNPROCESSABLE_CONTENT,
                    "REFERENCE_CURRENCY_MISMATCH", "All items must share one reference currency",
                    Map.of("currencies", currencies.currencies().stream().map(Currency::getCurrencyCode).sorted().toList()));
        };
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String detail,
            Map<String, Object> properties) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle("Order not created");
        problem.setProperty("code", code);
        properties.forEach(problem::setProperty);
        return ResponseEntity.status(status).body(problem);
    }

    private static CreateOrderCommand toCommand(String buyerId, CreateOrderRequest request) {
        if (buyerId.isBlank()) {
            throw new BadOrderRequestException(BUYER_HEADER + " must not be blank");
        }
        Currency currency;
        try {
            currency = Currency.getInstance(request.currency());
        } catch (IllegalArgumentException e) {
            throw new BadOrderRequestException("unknown currency " + request.currency());
        }
        Set<String> seen = new HashSet<>();
        List<CreateOrderCommand.Line> lines = request.lines().stream().map(line -> {
            if (!seen.add(line.itemId())) {
                throw new BadOrderRequestException("item " + line.itemId() + " appears in more than one line");
            }
            return new CreateOrderCommand.Line(new ItemId(line.itemId()), line.quantity());
        }).toList();
        return new CreateOrderCommand(new BuyerId(buyerId), new CountryCode(request.market()), currency,
                new IdempotencyKey(request.idempotencyKey()), lines);
    }
}
