package com.marketplace.order.adapters.out.persistence.command;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface OrderJpaRepository extends JpaRepository<OrderEntity, UUID> {

    @EntityGraph(attributePaths = "lines")
    Optional<OrderEntity> findByBuyerIdAndIdempotencyKey(String buyerId, String idempotencyKey);
}
