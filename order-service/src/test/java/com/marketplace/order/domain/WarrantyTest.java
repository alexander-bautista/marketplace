package com.marketplace.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class WarrantyTest {

    @Test
    void keepsDurationAsDeclared() {
        Warranty warranty = new Warranty(WarrantyType.SELLER, new WarrantyDuration(12, DurationUnit.MONTHS));

        assertThat(warranty.duration().value()).isEqualTo(12);
        assertThat(warranty.duration().unit()).isEqualTo(DurationUnit.MONTHS);
        assertThat(warranty.duration()).isNotEqualTo(new WarrantyDuration(365, DurationUnit.DAYS));
    }

    @Test
    void durationMustBePositive() {
        assertThatThrownBy(() -> new WarrantyDuration(0, DurationUnit.DAYS)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void typeAndDurationAreRequired() {
        assertThatThrownBy(() -> new Warranty(null, new WarrantyDuration(3, DurationUnit.YEARS)))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Warranty(WarrantyType.FACTORY, null)).isInstanceOf(NullPointerException.class);
    }
}
