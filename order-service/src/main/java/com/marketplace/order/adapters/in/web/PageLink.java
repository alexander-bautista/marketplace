package com.marketplace.order.adapters.in.web;

import com.marketplace.order.application.query.ListOrdersQuery;
import com.marketplace.order.application.query.OrderPosition;
import com.marketplace.order.application.query.Period;
import com.marketplace.order.domain.OrderId;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** The link to the next page of a list. Its cursor is a position as opaque text: not a secret, and it gives no access. */
final class PageLink {

    private static final String SEPARATOR = "_";

    private PageLink() {}

    /** Relative, like the address of an order. It carries the period already resolved, so it is the same in every page. */
    static String next(ListOrdersQuery query, Period period, OrderPosition last) {
        return "/orders?from=" + period.from() + "&to=" + period.to()
                + query.market().map(market -> "&market=" + market).orElse("")
                + "&limit=" + query.limit()
                + (query.withLines() ? "&include=" + ListOrdersParameters.LINES : "")
                + "&cursor=" + cursor(last);
    }

    static String cursor(OrderPosition position) {
        String text = position.createdAt() + SEPARATOR + position.orderId();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    static OrderPosition position(String cursor) {
        try {
            String[] parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split(SEPARATOR, 2);
            if (parts.length == 2) {
                return new OrderPosition(ListOrdersParameters.instant("cursor", parts[0]), OrderId.of(parts[1]));
            }
        } catch (IllegalArgumentException e) {
            // answered below, like a cursor without its two parts
        }
        throw new BadOrderRequestException("cursor is not valid: follow the link to the next page without changing it");
    }
}
