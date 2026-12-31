package com.marketplace.order.application.command.port;

import com.marketplace.order.application.command.RequestFingerprint;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.IdempotencyKey;
import com.marketplace.order.domain.Order;
import java.util.Optional;

/** Outbound port to order storage. */
public interface OrderRepository {

    Optional<StoredOrder> findByIdempotencyKey(BuyerId buyerId, IdempotencyKey key);

    /**
     * Stores a new order atomically with its lines.
     *
     * @return {@code false} when the buyer already has an order with the same idempotency key
     */
    boolean insert(Order order, RequestFingerprint fingerprint);
}
