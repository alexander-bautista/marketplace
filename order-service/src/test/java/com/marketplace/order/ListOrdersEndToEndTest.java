package com.marketplace.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** Listing orders over real HTTP, with Postgres in Testcontainers. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ListOrdersEndToEndTest {

    @LocalServerPort
    int port;

    final HttpClient http = HttpClient.newHttpClient();
    final String buyer = "B-" + UUID.randomUUID();
    final String otherBuyer = "B-" + UUID.randomUUID();

    String first;
    String second;
    String third;
    String ofOtherBuyer;

    @BeforeEach
    void createOrders() throws Exception {
        first = createOrder(buyer, "CO", "COP");
        second = createOrder(buyer, "PA", "USD");
        ofOtherBuyer = createOrder(otherBuyer, "CO", "COP");
        third = createOrder(buyer, "CO", "COP");
    }

    String createOrder(String buyerId, String market, String currency) throws Exception {
        var response = send(buyerId, HttpRequest.newBuilder(address("/orders"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"market": "%s", "currency": "%s", "idempotencyKey": "%s",
                         "lines": [{"itemId": "I-100", "quantity": 1}]}
                        """.formatted(market, currency, UUID.randomUUID()))));
        assertThat(response.statusCode()).isEqualTo(201);
        return response.body();
    }

    String list(String buyerId, String address) throws Exception {
        var response = send(buyerId, HttpRequest.newBuilder(address(address)));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return response.body();
    }

    List<String> listedIds(String buyerId, String parameters) throws Exception {
        return ids(list(buyerId, "/orders" + parameters));
    }

    static List<String> ids(String page) {
        return JsonPath.read(page, "$.orders[*].orderId");
    }

    static String next(String page) {
        return JsonPath.read(page, "$.next");
    }

    HttpResponse<String> send(String buyerId, HttpRequest.Builder request) throws Exception {
        return http.send(request.header("X-Buyer-Id", buyerId).build(), HttpResponse.BodyHandlers.ofString());
    }

    URI address(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    static String id(String order) {
        return JsonPath.read(order, "$.orderId");
    }

    static String createdAt(String order) {
        return JsonPath.read(order, "$.createdAt");
    }

    @Test
    void eachBuyerListsOnlyTheirOwnOrdersNewestFirst() throws Exception {
        assertThat(listedIds(buyer, "")).containsExactly(id(third), id(second), id(first));
        assertThat(listedIds(otherBuyer, "")).containsExactly(id(ofOtherBuyer));
        assertThat(listedIds("B-without-orders", "")).isEmpty();
    }

    @Test
    void thePeriodIncludesItsStartAndExcludesItsEnd() throws Exception {
        assertThat(listedIds(buyer, "?from=" + createdAt(second))).containsExactly(id(third), id(second));
        assertThat(listedIds(buyer, "?to=" + createdAt(second))).containsExactly(id(first));
        assertThat(listedIds(buyer, "?from=" + createdAt(first) + "&to=" + createdAt(third)))
                .containsExactly(id(second), id(first));
    }

    @Test
    void filtersByMarketAndLimitsTheOrders() throws Exception {
        assertThat(listedIds(buyer, "?market=CO")).containsExactly(id(third), id(first));
        assertThat(listedIds(buyer, "?market=JP")).isEmpty();
        assertThat(listedIds(buyer, "?limit=2")).containsExactly(id(third), id(second));
    }

    @Test
    void theLinksReturnEachOrderOnceEvenIfAnotherOneIsCreatedMeanwhile() throws Exception {
        String fourth = createOrder(buyer, "CO", "COP");
        String fifth = createOrder(buyer, "PA", "USD");

        String page = list(buyer, "/orders?limit=2");
        createOrder(buyer, "CO", "COP");
        List<List<String>> pages = new ArrayList<>(List.of(ids(page)));
        while (next(page) != null) {
            page = list(buyer, next(page));
            pages.add(ids(page));
        }

        assertThat(pages).containsExactly(List.of(id(fifth), id(fourth)), List.of(id(third), id(second)),
                List.of(id(first)));
    }

    @Test
    void theLinkOfABuyerShowsNothingOfThemToAnotherOne() throws Exception {
        String link = next(list(buyer, "/orders?limit=1"));

        assertThat(ids(list(otherBuyer, link))).doesNotContain(id(first), id(second), id(third));
    }

    @Test
    void theLinesComeOnlyOnDemandAndAlsoInTheNextPage() throws Exception {
        assertThat(JsonPath.<List<Object>>read(list(buyer, "/orders"), "$.orders[*].lines")).isEmpty();

        String page = list(buyer, "/orders?limit=2&include=lines");
        assertThat(JsonPath.<List<String>>read(page, "$.orders[*].lines[*].itemId")).containsExactly("I-100", "I-100");
        assertThat(JsonPath.<List<String>>read(list(buyer, next(page)), "$.orders[*].lines[*].itemId"))
                .containsExactly("I-100");
    }
}
