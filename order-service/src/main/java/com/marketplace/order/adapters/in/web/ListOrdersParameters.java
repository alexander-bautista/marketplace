package com.marketplace.order.adapters.in.web;

import com.marketplace.order.application.query.ListOrdersQuery;
import com.marketplace.order.domain.CountryCode;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/** Reads the parameters of the list from the URL. One that is malformed is a 400 that names it. */
final class ListOrdersParameters {

    private static final int MAX_LIMIT = 100;
    private static final int MAX_YEAR = 9999; // Java accepts years that PostgreSQL cannot store

    private ListOrdersParameters() {}

    static ListOrdersQuery parse(String buyerId, String from, String to, String market, int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new BadOrderRequestException("limit must be between 1 and " + MAX_LIMIT);
        }
        return new ListOrdersQuery(BuyerHeader.parse(buyerId), instant("from", from), instant("to", to),
                market(market), limit);
    }

    private static Optional<Instant> instant(String name, String value) {
        if (value == null) {
            return Optional.empty();
        }
        try {
            OffsetDateTime time = OffsetDateTime.parse(value);
            if (time.getYear() >= 1 && time.getYear() <= MAX_YEAR) {
                return Optional.of(time.toInstant());
            }
        } catch (DateTimeParseException e) {
            // answered below, like a year out of range
        }
        throw new BadOrderRequestException(name + " must be a date and time with time zone, such as 2025-01-01T00:00:00Z."
                + " In a URL, write the + of a time zone as %2B");
    }

    private static Optional<CountryCode> market(String value) {
        try {
            return Optional.ofNullable(value).map(CountryCode::new);
        } catch (IllegalArgumentException e) {
            throw new BadOrderRequestException("market must be a country code of two uppercase letters, such as CO");
        }
    }
}
