package com.marketplace.order.adapters.in.web;

import com.marketplace.order.domain.BuyerId;

/** Temporary buyer identification until authentication exists: the caller writes it, so it proves nothing. */
final class BuyerHeader {

    static final String NAME = "X-Buyer-Id";

    private BuyerHeader() {}

    static BuyerId parse(String value) {
        if (value.isBlank()) {
            throw new BadOrderRequestException(NAME + " must not be blank");
        }
        return new BuyerId(value);
    }
}
