package com.marketplace.order.adapters.out.persistence.command;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
class OrderEntity {

    @Id
    UUID id;

    @Column(name = "buyer_id", nullable = false, length = 100)
    String buyerId;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    String idempotencyKey;

    @Column(name = "request_fingerprint", nullable = false, length = 64)
    String requestFingerprint;

    @Column(name = "seller_id", nullable = false, length = 100)
    String sellerId;

    @Column(name = "seller_country", nullable = false, length = 2)
    String sellerCountry;

    @Column(nullable = false, length = 2)
    String market;

    @Column(nullable = false, length = 3)
    String currency;

    @Column(nullable = false, length = 20)
    String status;

    @Column(name = "buyer_total_amount", nullable = false, precision = 19, scale = 4)
    BigDecimal buyerTotalAmount;

    @Column(name = "buyer_total_currency", nullable = false, length = 3)
    String buyerTotalCurrency;

    @Column(name = "seller_total_amount", nullable = false, precision = 19, scale = 4)
    BigDecimal sellerTotalAmount;

    @Column(name = "seller_total_currency", nullable = false, length = 3)
    String sellerTotalCurrency;

    /** Null until first persisted, so Spring Data treats the entity as new. */
    @Version
    Long version;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    Instant updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id.lineNumber")
    List<OrderLineEntity> lines = new ArrayList<>();
}
