package com.marketplace.order.playgroud;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("greeting")
record GreetingProperties(String prefix) {}