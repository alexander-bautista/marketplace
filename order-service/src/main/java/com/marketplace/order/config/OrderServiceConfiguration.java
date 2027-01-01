package com.marketplace.order.config;

import com.marketplace.order.application.command.CreateOrderService;
import com.marketplace.order.application.command.CreateOrderUseCase;
import com.marketplace.order.application.command.port.ItemCatalog;
import com.marketplace.order.application.command.port.MarketCatalog;
import com.marketplace.order.application.command.port.OrderRepository;
import com.marketplace.order.application.query.GetOrderService;
import com.marketplace.order.application.query.GetOrderUseCase;
import com.marketplace.order.application.query.ListOrdersService;
import com.marketplace.order.application.query.ListOrdersUseCase;
import com.marketplace.order.application.query.port.OrderQueries;
import com.marketplace.order.domain.OrderId;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the framework-free application layer into Spring. */
@Configuration(proxyBeanMethods = false)
class OrderServiceConfiguration {

    /** In microseconds, as PostgreSQL stores them, so a new order and the same one read later show the same time. */
    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.of(1, ChronoUnit.MICROS));
    }

    @Bean
    CreateOrderUseCase createOrderUseCase(ItemCatalog itemCatalog, MarketCatalog marketCatalog,
            OrderRepository orderRepository, Clock clock) {
        return new CreateOrderService(itemCatalog, marketCatalog, orderRepository, clock, () -> new OrderId(UUID.randomUUID()));
    }

    @Bean
    GetOrderUseCase getOrderUseCase(OrderQueries orderQueries) {
        return new GetOrderService(orderQueries);
    }

    @Bean
    ListOrdersUseCase listOrdersUseCase(OrderQueries orderQueries, Clock clock) {
        return new ListOrdersService(orderQueries, clock);
    }
}
