package com.marketplace.order.application.command.port;

import com.marketplace.order.application.command.RequestFingerprint;
import com.marketplace.order.domain.Order;
import java.util.Objects;

/** An order as stored, with the fingerprint of the request that created it. */
public record StoredOrder(Order order, RequestFingerprint fingerprint) {

    public StoredOrder {
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(fingerprint, "fingerprint");
    }
}
