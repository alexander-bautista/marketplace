package com.marketplace.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The service-runtime graceful shutdown scenarios. Closing the application context runs the same shutdown that
 * {@code SIGTERM} triggers; the image smoke test checks the real signal.
 *
 * <p>Each test starts and closes its own application. Postgres lives outside the application, as in production, so
 * the measured shutdown does not include stopping the database container.
 */
@Testcontainers
class GracefulShutdownTest {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(TestcontainersConfiguration.POSTGRES_IMAGE);

    /** Test-only endpoint that holds a request open for a given time. It is never part of the packaged service. */
    @RestController
    static class SlowController {

        static volatile CountDownLatch started = new CountDownLatch(1);

        @GetMapping("/test/slow")
        String slow(@RequestParam long millis) throws InterruptedException {
            started.countDown();
            Thread.sleep(millis);
            return "done";
        }

        @GetMapping("/test/fast")
        String fast() {
            return "fast";
        }
    }

    ConfigurableApplicationContext context;

    int port;

    @BeforeEach
    void startApplication() {
        context = new SpringApplicationBuilder(OrderServiceApplication.class, SlowController.class)
                .properties(
                        "server.port=0",
                        "spring.datasource.url=" + postgres.getJdbcUrl(),
                        "spring.datasource.username=" + postgres.getUsername(),
                        "spring.datasource.password=" + postgres.getPassword())
                .run();
        port = context.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
    }

    @AfterEach
    void closeApplication() {
        context.close();
    }

    @Test
    void aRequestInProgressAtShutdownCompletesWithItsNormalResponse() throws Exception {
        CompletableFuture<HttpResponse<String>> inFlight = sendInBackground("/test/slow?millis=1500");
        awaitSlowRequestStarted();

        context.close();

        HttpResponse<String> response = inFlight.get(5, TimeUnit.SECONDS);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("done");
    }

    @Test
    void aNewRequestAfterShutdownStartedIsRefused() throws Exception {
        CompletableFuture<HttpResponse<String>> inFlight = sendInBackground("/test/slow?millis=4000");
        awaitSlowRequestStarted();

        CompletableFuture<Void> shutdown = CompletableFuture.runAsync(context::close);

        assertThat(newRequestIsRefusedWithin(Duration.ofSeconds(3))).isTrue();
        assertThat(inFlight.get(10, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
        shutdown.get(10, TimeUnit.SECONDS);
    }

    @Test
    void aRequestLongerThanTheGracePeriodDoesNotHoldTheShutdown() throws Exception {
        sendInBackground("/test/slow?millis=30000");
        awaitSlowRequestStarted();

        long start = System.nanoTime();
        context.close();
        Duration shutdownTime = Duration.ofNanos(System.nanoTime() - start);

        assertThat(shutdownTime).isLessThan(Duration.ofSeconds(10));
    }

    private CompletableFuture<HttpResponse<String>> sendInBackground(String path) {
        SlowController.started = new CountDownLatch(1);
        return HttpClient.newHttpClient().sendAsync(request(path), HttpResponse.BodyHandlers.ofString());
    }

    private void awaitSlowRequestStarted() throws InterruptedException {
        assertThat(SlowController.started.await(5, TimeUnit.SECONDS)).isTrue();
    }

    /** Polls with fresh connections, so a kept-alive connection is never reused. */
    private boolean newRequestIsRefusedWithin(Duration limit) throws InterruptedException {
        long deadline = System.nanoTime() + limit.toNanos();
        while (System.nanoTime() < deadline) {
            try (HttpClient client = HttpClient.newHttpClient()) {
                client.send(request("/test/fast"), HttpResponse.BodyHandlers.ofString());
            } catch (IOException refused) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }

    private HttpRequest request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(40))
                .GET()
                .build();
    }
}
