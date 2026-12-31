package com.marketplace.order.adapters.out.persistence.command;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "order_lines")
class OrderLineEntity {

    @Embeddable
    static class Key {

        @Column(name = "order_id")
        UUID orderId;

        @Column(name = "line_number")
        Integer lineNumber;

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && Objects.equals(orderId, key.orderId)
                    && Objects.equals(lineNumber, key.lineNumber);
        }

        @Override
        public int hashCode() {
            return Objects.hash(orderId, lineNumber);
        }
    }

    @EmbeddedId
    Key id = new Key();

    @MapsId("orderId")
    @ManyToOne(optional = false)
    @JoinColumn(name = "order_id")
    OrderEntity order;

    @Column(name = "item_id", nullable = false, length = 100)
    String itemId;

    @Column(name = "user_product_id", nullable = false, length = 100)
    String userProductId;

    @Column(nullable = false, length = 500)
    String title;

    @Column(nullable = false)
    int quantity;

    @Column(name = "local_unit_amount", nullable = false, precision = 19, scale = 4)
    BigDecimal localUnitAmount;

    @Column(name = "local_currency", nullable = false, length = 3)
    String localCurrency;

    @Column(name = "reference_unit_amount", nullable = false, precision = 19, scale = 4)
    BigDecimal referenceUnitAmount;

    @Column(name = "reference_currency", nullable = false, length = 3)
    String referenceCurrency;

    @Column(name = "fx_from", length = 3)
    String fxFrom;

    @Column(name = "fx_to", length = 3)
    String fxTo;

    @Column(name = "fx_rate", precision = 19, scale = 8)
    BigDecimal fxRate;

    @Column(name = "fx_as_of")
    Instant fxAsOf;

    @Column(name = "fx_source", length = 100)
    String fxSource;

    @Column(name = "warranty_type", length = 20)
    String warrantyType;

    @Column(name = "warranty_value")
    Integer warrantyValue;

    @Column(name = "warranty_unit", length = 10)
    String warrantyUnit;
}
