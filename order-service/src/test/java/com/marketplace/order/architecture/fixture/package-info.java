/**
 * Deliberately non-conforming classes used only by {@code LayerRulesTest} to prove the layer rules
 * detect violations. Each subpackage is an isolated base package for one case.
 *
 * <p>Fixtures must not use Spring stereotypes or {@code @Entity}: {@code @SpringBootTest} scans test
 * classes too, so they would leak into the application context.
 */
package com.marketplace.order.architecture.fixture;
