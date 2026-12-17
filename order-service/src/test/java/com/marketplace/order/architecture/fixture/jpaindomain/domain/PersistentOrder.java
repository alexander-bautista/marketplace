package com.marketplace.order.architecture.fixture.jpaindomain.domain;

import jakarta.persistence.EntityManager;

/** Violation: a domain class depending on JPA. Uses a field type, not {@code @Entity}, to stay out of entity scanning. */
public class PersistentOrder {

    private EntityManager entityManager;
}
