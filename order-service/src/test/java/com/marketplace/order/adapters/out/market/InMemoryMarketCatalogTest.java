package com.marketplace.order.adapters.out.market;

import static org.assertj.core.api.Assertions.assertThat;

import com.marketplace.order.domain.CountryCode;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class InMemoryMarketCatalogTest {

    private final InMemoryMarketCatalog marketCatalog = new InMemoryMarketCatalog();

    @Test
    void knowsTheOperatedMarketsAndTheirCurrencies() {
        assertThat(marketCatalog.find(new CountryCode("CO"))).hasValueSatisfying(m -> assertThat(m.currency()).isEqualTo(Currency.getInstance("COP")));
        assertThat(marketCatalog.find(new CountryCode("BR"))).hasValueSatisfying(m -> assertThat(m.currency()).isEqualTo(Currency.getInstance("BRL")));
        assertThat(marketCatalog.find(new CountryCode("AR"))).hasValueSatisfying(m -> assertThat(m.currency()).isEqualTo(Currency.getInstance("ARS")));
        assertThat(marketCatalog.find(new CountryCode("PA"))).hasValueSatisfying(m -> assertThat(m.currency()).isEqualTo(Currency.getInstance("USD")));
        assertThat(marketCatalog.find(new CountryCode("EC"))).hasValueSatisfying(m -> assertThat(m.currency()).isEqualTo(Currency.getInstance("USD")));
    }

    @Test
    void doesNotOperateEverywhere() {
        assertThat(marketCatalog.find(new CountryCode("JP"))).isEmpty();
    }
}
