package com.marketplace.order.adapters.in.web;

import com.marketplace.order.application.query.GetOrderResult;
import com.marketplace.order.application.query.GetOrderUseCase;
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
import org.springframework.web.bind.annotation.RestController;

/** The queries of a buyer about their own orders. */
@RestController
@RequestMapping("/orders")
class OrderQueryController {

    private final GetOrderUseCase getOrder;

    OrderQueryController(GetOrderUseCase getOrder) {
        this.getOrder = getOrder;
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

    private static ResponseEntity<ProblemDetail> notFound(OrderId orderId) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,
                "The buyer has no order " + orderId);
        problem.setTitle("Order not found");
        problem.setProperty("code", "ORDER_NOT_FOUND");
        problem.setProperty("orderId", orderId.toString());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }
}
