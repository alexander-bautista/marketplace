package com.marketplace.order;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	@Bean
	OrderPostgresContainer postgresContainer() {
		return new OrderPostgresContainer();
	}

	@Bean
	DynamicPropertyRegistrar databaseUsers(OrderPostgresContainer postgres) {
		return postgres::register;
	}

}
