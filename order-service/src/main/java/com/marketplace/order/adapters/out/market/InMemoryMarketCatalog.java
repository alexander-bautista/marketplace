package com.marketplace.order.adapters.out.market;

import com.marketplace.order.application.command.port.MarketCatalog;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.Market;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** MarketCatalog where the marketplace operates. Fixed until a configuration or market service exists. */
@Component
class InMemoryMarketCatalog implements MarketCatalog {

    private static final Map<CountryCode, Market> MARKETS = Stream.of(
                    market("CO", "COP"), market("BR", "BRL"), market("AR", "ARS"),
                    market("PA", "USD"), market("EC", "USD"))
            .collect(Collectors.toUnmodifiableMap(Market::code, Function.identity()));

    private static Market market(String code, String currency) {
        return new Market(new CountryCode(code), Currency.getInstance(currency));
    }

    @Override
    public Optional<Market> find(CountryCode code) {
        return Optional.ofNullable(MARKETS.get(code));
    }
}
