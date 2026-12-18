package com.marketplace.order.playgroud;

import org.springframework.stereotype.Service;

@Service
class GreetingService {
    private final String prefix;

    public GreetingService(GreetingProperties props) {
        this.prefix = props.prefix();
    }
    String greet(String name) {
        return prefix + " " + name;
    }
}
