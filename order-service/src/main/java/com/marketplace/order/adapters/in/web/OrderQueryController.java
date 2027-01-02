package com.marketplace.order.adapters.in.web;

import com.marketplace.order.application.query.GetOrderResult;
import com.marketplace.order.application.query.GetOrderUseCase;
import com.marketplace.order.application.query.ListOrdersQuery;
import com.marketplace.order.application.query.ListOrdersResult;
import com.marketplace.order.application.query.ListOrdersUseCase;
import com.marketplace.order.domain.OrderId;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The queries of a buyer about their own orders. */
@RestController
@RequestMapping("/orders")
class OrderQueryController {

    private final GetOrderUseCase getOrder;
    private final ListOrdersUseCase listOrders;

    OrderQueryController(GetOrderUseCase getOrder, ListOrdersUseCase listOrders) {
        this.getOrder = getOrder;
        this.listOrders = listOrders;
    }

    /** Relative, so it does not depend on the proxy in front of the service. */
    static URI addressOf(OrderId orderId) {
        return URI.create("/orders/" + orderId);
    }

    @GetMapping("/{orderId}")
    ResponseEntity<?> get(@PathVariable UUID orderId, @RequestHeader(BuyerHeader.NAME) String buyerId) {
        return switch (getOrder.get(new OrderId(orderId), BuyerHeader.parse(buyerId))) {
            case GetOrderResult.Found found -> ResponseEntity.ok(OrderResponse.of(found.order()));
            case GetOrderResult.NotFound missing -> notFound(missing.orderId());
        };
    }

    @GetMapping
    OrderListResponse list(@RequestHeader(BuyerHeader.NAME) String buyerId,
            @RequestParam(required = false) String from, @RequestParam(required = false) String to,
            @RequestParam(required = false) String market, @RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String include, @RequestParam(required = false) String cursor) {
        ListOrdersQuery query = ListOrdersParameters.parse(buyerId, from, to, market, limit, include, cursor);
        return switch (listOrders.list(query)) {
            case ListOrdersResult.Listed listed -> OrderListResponse.of(query, listed);
            case ListOrdersResult.InvalidPeriod invalid -> throw new BadOrderRequestException(
                    "The period must start before it ends: from (" + invalid.from() + ") to (" + invalid.to() + ")");
        };
    }

    private static ResponseEntity<ProblemDetail> notFound(OrderId orderId) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,
                "The buyer has no order " + orderId);
        problem.setTitle("Order not found");
        problem.setProperty("code", "ORDER_NOT_FOUND");
        problem.setProperty("orderId", orderId.toString());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }
}
