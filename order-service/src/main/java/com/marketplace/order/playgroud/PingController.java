package com.marketplace.order.playgroud;
import java.time.Instant;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/ping")

class PingController {
    private final GreetingService greetingService;

    public PingController(GreetingService greetingService) {
        this.greetingService = greetingService;
    }
        
    record PingResponse(String message, String thread, Instant at) {}
    
    @GetMapping("/{name}")
    PingResponse ping(@PathVariable String name) {
        return new PingResponse(greetingService.greet(name), Thread.currentThread().getName(), Instant.now());
    }
}
