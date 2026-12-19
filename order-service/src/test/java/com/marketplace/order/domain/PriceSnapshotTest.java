package com.marketplace.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PriceSnapshotTest {

    private static final Currency USD = Currency.getInstance("USD");
    private static final Currency COP = Currency.getInstance("COP");
    private static final Currency EUR = Currency.getInstance("EUR");
    private static final Instant AS_OF = Instant.parse("2026-12-17T14:00:00Z");

    private static ExchangeRate usdToCop() {
        return new ExchangeRate(USD, COP, new BigDecimal("4139.00"), AS_OF, "pricing");
    }

    @Test
    void exchangeRateMustBePositive() {
        assertThatThrownBy(() -> new ExchangeRate(USD, COP, BigDecimal.ZERO, AS_OF, "pricing"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void exchangeRateNeedsASource() {
        assertThatThrownBy(() -> new ExchangeRate(USD, COP, BigDecimal.ONE, AS_OF, " "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ratesWithTheSameValueAreEqualWhateverTheirScale() {
        assertThat(new ExchangeRate(USD, COP, new BigDecimal("4139"), AS_OF, "pricing"))
                .isEqualTo(new ExchangeRate(USD, COP, new BigDecimal("4139.0000000000"), AS_OF, "pricing"));
    }

    @Test
    void rateIsWrittenWithAtLeastTwoDecimals() {
        assertThat(new ExchangeRate(USD, COP, new BigDecimal("4139"), AS_OF, "pricing").rate()).hasToString("4139.00");
        assertThat(new ExchangeRate(USD, COP, new BigDecimal("5.4"), AS_OF, "pricing").rate()).hasToString("5.40");
    }

    @Test
    void rateBelowOneKeepsItsPrecisionUpToEightDecimals() {
        assertThat(new ExchangeRate(COP, USD, new BigDecimal("0.000242"), AS_OF, "pricing").rate())
                .hasToString("0.000242");
        assertThat(new ExchangeRate(COP, USD, new BigDecimal("0.00024160"), AS_OF, "pricing").rate())
                .hasToString("0.0002416");
    }

    @Test
    void rateWithMoreThanEightDecimalsIsRejected() {
        assertThatThrownBy(() -> new ExchangeRate(COP, USD, new BigDecimal("0.000241604"), AS_OF, "pricing"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("8 decimals");
    }

    @Test
    void keepsLocalReferenceAndRateAsGiven() {
        PriceSnapshot price = new PriceSnapshot(Money.of("41390", COP), Money.of("10.00", USD), Optional.of(usdToCop()));

        assertThat(price.local()).isEqualTo(Money.of("41390", COP));
        assertThat(price.reference()).isEqualTo(Money.of("10.00", USD));
        assertThat(price.fx()).contains(usdToCop());
    }

    @Test
    void rateMustGoFromReferenceToLocalCurrency() {
        ExchangeRate eurToCop = new ExchangeRate(EUR, COP, new BigDecimal("4500"), AS_OF, "pricing");

        assertThatThrownBy(() -> new PriceSnapshot(Money.of("41390", COP), Money.of("10.00", USD), Optional.of(eurToCop)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rateIsRequiredWhenCurrenciesDiffer() {
        assertThatThrownBy(() -> new PriceSnapshot(Money.of("41390", COP), Money.of("10.00", USD), Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rateMayBeAbsentWhenCurrenciesAreEqual() {
        PriceSnapshot price = new PriceSnapshot(Money.of("10.50", USD), Money.of("10.00", USD), Optional.empty());

        assertThat(price.fx()).isEmpty();
    }
}
