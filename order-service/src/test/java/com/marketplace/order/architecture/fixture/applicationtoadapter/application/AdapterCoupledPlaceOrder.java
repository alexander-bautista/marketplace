package com.marketplace.order.architecture.fixture.applicationtoadapter.application;

import com.marketplace.order.architecture.fixture.applicationtoadapter.adapters.OrderJpaRepository;

/** Violation: an application class depending on an adapter instead of a port. */
public class AdapterCoupledPlaceOrder {

    private OrderJpaRepository repository;
}
