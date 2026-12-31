package com.marketplace.order.application.query;

import java.time.Instant;

/** A span of time that includes its start and excludes its end, so consecutive periods never share an order. */
public record Period(Instant from, Instant to) {}
