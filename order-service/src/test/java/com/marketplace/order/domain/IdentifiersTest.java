package com.marketplace.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IdentifiersTest {

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    void textIdentifiersRejectBlankValues(String blank) {
        assertThatThrownBy(() -> new BuyerId(blank)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SellerId(blank)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ItemId(blank)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UserProductId(blank)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IdempotencyKey(blank)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void idempotencyKeyHasAMaximumLength() {
        assertThat(new IdempotencyKey("k".repeat(100)).value()).hasSize(100);
        assertThatThrownBy(() -> new IdempotencyKey("k".repeat(101))).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"co", "COL", "C", "1A", ""})
    void countryCodeIsTwoUppercaseLetters(String invalid) {
        assertThatThrownBy(() -> new CountryCode(invalid)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void countryCodeAcceptsIsoAlpha2() {
        assertThat(new CountryCode("CO").value()).isEqualTo("CO");
    }

    @Test
    void orderIdWrapsAUuid() {
        UUID uuid = UUID.randomUUID();
        assertThat(new OrderId(uuid).value()).isEqualTo(uuid);
        assertThat(OrderId.of(uuid.toString())).isEqualTo(new OrderId(uuid));
    }

    @Test
    void marketHasACodeAndACurrency() {
        Market panama = new Market(new CountryCode("PA"), Currency.getInstance("USD"));
        Market ecuador = new Market(new CountryCode("EC"), Currency.getInstance("USD"));

        assertThat(panama.currency()).isEqualTo(ecuador.currency());
        assertThat(panama).isNotEqualTo(ecuador);
    }
}
