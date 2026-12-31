package com.marketplace.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** Reading one order over real HTTP, with Postgres in Testcontainers. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class GetOrderEndToEndTest {

    @LocalServerPort
    int port;

    final HttpClient http = HttpClient.newHttpClient();
    final String buyer = "B-" + UUID.randomUUID();

    HttpResponse<String> createOrder(String market, String currency, String lines) throws Exception {
        var response = send(HttpRequest.newBuilder(address("/orders"))
                .header("X-Buyer-Id", buyer)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"market": "%s", "currency": "%s", "idempotencyKey": "K-1", "lines": [%s]}
                        """.formatted(market, currency, lines))));
        assertThat(response.statusCode()).isEqualTo(201);
        return response;
    }

    HttpResponse<String> get(String path, String buyerId) throws Exception {
        return send(HttpRequest.newBuilder(address(path)).header("X-Buyer-Id", buyerId));
    }

    HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    URI address(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    static String location(HttpResponse<String> created) {
        return created.headers().firstValue("Location").orElseThrow();
    }

    static Map<String, Object> json(HttpResponse<String> response) {
        return JsonPath.read(response.body(), "$");
    }

    @Test
    void theLocationOfANewOrderReturnsTheSameOrder() throws Exception {
        // I-200 has no warranty.
        var created = createOrder("CO", "COP", """
                {"itemId": "I-200", "quantity": 1}, {"itemId": "I-100", "quantity": 2}""");

        assertThat(location(created)).isEqualTo("/orders/" + json(created).get("orderId"));
        var read = get(location(created), buyer);

        assertThat(read.statusCode()).isEqualTo(200);
        assertThat(json(read)).isEqualTo(json(created));
        assertThat(JsonPath.<List<String>>read(read.body(), "$.lines[*].itemId")).containsExactly("I-200", "I-100");
    }

    @Test
    void anOrderWithoutExchangeRateIsTheSameToo() throws Exception {
        var created = createOrder("PA", "USD", "{\"itemId\": \"I-100\", \"quantity\": 1}");

        assertThat(json(get(location(created), buyer))).isEqualTo(json(created));
    }

    @Test
    void theOrderOfAnotherBuyerLooksLikeOneThatDoesNotExist() throws Exception {
        var created = createOrder("CO", "COP", "{\"itemId\": \"I-100\", \"quantity\": 1}");
        String existing = (String) json(created).get("orderId");
        String missing = UUID.randomUUID().toString();

        var ofAnotherBuyer = get("/orders/" + existing, "B-other");
        var notExisting = get("/orders/" + missing, "B-other");

        assertThat(ofAnotherBuyer.statusCode()).isEqualTo(404);
        assertThat(json(ofAnotherBuyer)).containsEntry("code", "ORDER_NOT_FOUND");
        assertThat(notExisting.statusCode()).isEqualTo(404);
        assertThat(ofAnotherBuyer.body().replace(existing, "ID")).isEqualTo(notExisting.body().replace(missing, "ID"));
    }
}
