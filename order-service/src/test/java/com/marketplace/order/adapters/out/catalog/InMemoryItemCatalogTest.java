package com.marketplace.order.adapters.out.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.ItemId;
import com.marketplace.order.domain.Money;
import com.marketplace.order.domain.SellerId;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class InMemoryItemCatalogTest {

    private final InMemoryItemCatalog itemCatalog = new InMemoryItemCatalog();

    @Test
    void sameItemHasDifferentConditionsPerMarket() {
        var co = itemCatalog.find(new ItemId("I-100"), new CountryCode("CO")).orElseThrow();
        var pa = itemCatalog.find(new ItemId("I-100"), new CountryCode("PA")).orElseThrow();

        assertThat(co.price().local()).isEqualTo(Money.of("41390", Currency.getInstance("COP")));
        assertThat(co.price().fx()).isPresent();
        assertThat(pa.price().local()).isEqualTo(Money.of("10.50", Currency.getInstance("USD")));
        assertThat(pa.price().fx()).isEmpty();
        assertThat(co.userProductId()).isEqualTo(pa.userProductId());
        assertThat(co.market()).isEqualTo(new CountryCode("CO"));
    }

    @Test
    void itemNotOfferedInAMarketIsNotFound() {
        assertThat(itemCatalog.find(new ItemId("I-100"), new CountryCode("BR"))).isEmpty();
        assertThat(itemCatalog.find(new ItemId("I-999"), new CountryCode("CO"))).isEmpty();
    }

    @Test
    void coversTheSpecScenarios() {
        CountryCode co = new CountryCode("CO");
        assertThat(itemCatalog.find(new ItemId("I-100"), co).orElseThrow().sellerCountry()).isEqualTo(new CountryCode("CN"));
        assertThat(itemCatalog.find(new ItemId("I-200"), co).orElseThrow().warranty()).isEmpty();
        assertThat(itemCatalog.find(new ItemId("I-300"), co).orElseThrow().sellerId()).isEqualTo(new SellerId("S-2"));
        assertThat(itemCatalog.find(new ItemId("I-400"), co).orElseThrow().price().reference().currency())
                .isEqualTo(Currency.getInstance("EUR"));
    }
}
