package com.marketplace.order.application.command.port;

import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.Market;
import java.util.Optional;

/** Outbound port: the markets where the marketplace operates. */
public interface MarketCatalog {

    Optional<Market> find(CountryCode code);
}
