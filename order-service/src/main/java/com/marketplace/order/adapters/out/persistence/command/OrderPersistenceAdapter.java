package com.marketplace.order.adapters.out.persistence.command;

import com.marketplace.order.application.command.RequestFingerprint;
import com.marketplace.order.application.command.port.OrderRepository;
import com.marketplace.order.application.command.port.StoredOrder;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.IdempotencyKey;
import com.marketplace.order.domain.Order;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Stores orders in Postgres through JPA. */
@Component
class OrderPersistenceAdapter implements OrderRepository {

    static final String IDEMPOTENCY_CONSTRAINT = "uk_orders_buyer_idempotency_key";

    private final OrderJpaRepository jpa;

    OrderPersistenceAdapter(OrderJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StoredOrder> findByIdempotencyKey(BuyerId buyerId, IdempotencyKey key) {
        return jpa.findByBuyerIdAndIdempotencyKey(buyerId.value(), key.value()).map(OrderEntityMapper::toStored);
    }

    /**
     * Inserts the order and its lines in their own transaction. Must not run inside a caller's
     * transaction: a violated unique key would leave that transaction rollback-only.
     */
    @Override
    public boolean insert(Order order, RequestFingerprint fingerprint) {
        try {
            jpa.saveAndFlush(OrderEntityMapper.toEntity(order, fingerprint));
            return true;
        } catch (DataIntegrityViolationException e) {
            if (violates(e, IDEMPOTENCY_CONSTRAINT)) {
                return false;
            }
            throw e;
        }
    }

    private static boolean violates(Throwable error, String constraint) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && constraint.equalsIgnoreCase(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }
}
