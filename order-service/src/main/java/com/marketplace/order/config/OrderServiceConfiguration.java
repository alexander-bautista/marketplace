package com.marketplace.order.config;

import com.marketplace.order.application.CreateOrderService;
import com.marketplace.order.application.CreateOrderUseCase;
import com.marketplace.order.application.port.ItemCatalog;
import com.marketplace.order.application.port.MarketCatalog;
import com.marketplace.order.application.port.OrderRepository;
import com.marketplace.order.domain.OrderId;
import java.time.Clock;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the framework-free application layer into Spring. */
@Configuration(proxyBeanMethods = false)
class OrderServiceConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    CreateOrderUseCase createOrderUseCase(ItemCatalog itemCatalog, MarketCatalog marketCatalog,
            OrderRepository orderRepository, Clock clock) {
        return new CreateOrderService(itemCatalog, marketCatalog, orderRepository, clock, () -> new OrderId(UUID.randomUUID()));
    }
}
