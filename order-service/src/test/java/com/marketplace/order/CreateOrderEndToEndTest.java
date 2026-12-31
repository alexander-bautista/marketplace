package com.marketplace.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.marketplace.order.application.command.port.ItemCatalog;
import com.marketplace.order.application.command.port.ItemConditions;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.ItemId;
import com.marketplace.order.domain.Money;
import com.marketplace.order.domain.PriceSnapshot;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/** The order-creation spec scenarios over real HTTP, with Postgres in Testcontainers. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, CreateOrderEndToEndTest.RepricingCatalogConfiguration.class})
class CreateOrderEndToEndTest {

    /** The seed catalog, with the option to reprice an item in a market after an order was placed. */
    static final class RepricingCatalog implements ItemCatalog {

        private final ItemCatalog seed;
        private final Map<String, Money> repriced = new ConcurrentHashMap<>();

        RepricingCatalog(ItemCatalog seed) {
            this.seed = seed;
        }

        void reprice(String itemId, String market, Money local) {
            repriced.put(itemId + "@" + market, local);
        }

        @Override
        public Optional<ItemConditions> find(ItemId itemId, CountryCode market) {
            return seed.find(itemId, market).map(item -> {
                Money local = repriced.get(itemId.value() + "@" + market.value());
                if (local == null) {
                    return item;
                }
                var price = new PriceSnapshot(local, item.price().reference(), item.price().fx());
                return new ItemConditions(item.itemId(), item.market(), item.userProductId(), item.sellerId(),
                        item.sellerCountry(), item.title(), price, item.warranty());
            });
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RepricingCatalogConfiguration {

        @Bean
        @Primary
        RepricingCatalog repricingCatalog(@Qualifier("inMemoryItemCatalog") ItemCatalog seed) {
            return new RepricingCatalog(seed);
        }
    }

    record Response(int status, DocumentContext json) {

        <T> T read(String path) {
            return json.read(path);
        }
    }

    @LocalServerPort
    int port;

    @Autowired
    RepricingCatalog repricingItemCatalog;

    @Autowired
    JdbcTemplate jdbc;

    final HttpClient http = HttpClient.newHttpClient();

    static String newBuyer() {
        return "B-" + UUID.randomUUID();
    }

    static String body(String market, String currency, String key, String lines) {
        return """
                {"market": "%s", "currency": "%s", "idempotencyKey": "%s", "lines": [%s]}
                """.formatted(market, currency, key, lines);
    }

    static String line(String itemId, int quantity) {
        return "{\"itemId\": \"%s\", \"quantity\": %d}".formatted(itemId, quantity);
    }

    Response post(String buyer, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/orders"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (buyer != null) {
            request.header("X-Buyer-Id", buyer);
        }
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Response(response.statusCode(), JsonPath.parse(response.body().isEmpty() ? "{}" : response.body()));
    }

    int ordersOf(String buyer) {
        return jdbc.queryForObject("SELECT count(*) FROM orders WHERE buyer_id = ?", Integer.class, buyer);
    }

    // Requirement: Create an order from items offered in a market

    @Test
    void orderCreated() throws Exception {
        String buyer = newBuyer();

        Response response = post(buyer, body("CO", "COP", "K-1", line("I-100", 2) + "," + line("I-200", 1)));

        assertThat(response.status()).isEqualTo(201);
        assertThat((String) response.read("$.orderId")).isNotBlank();
        assertThat((String) response.read("$.status")).isEqualTo("CREATED");
        assertThat((String) response.read("$.buyerId")).isEqualTo(buyer);
        assertThat((String) response.read("$.sellerId")).isEqualTo("S-1");
        assertThat((String) response.read("$.market")).isEqualTo("CO");
        assertThat((String) response.read("$.currency")).isEqualTo("COP");
        assertThat(ordersOf(buyer)).isEqualTo(1);
    }

    @Test
    void crossBorderSeller() throws Exception {
        Response response = post(newBuyer(), body("CO", "COP", "K-1", line("I-100", 1)));

        assertThat(response.status()).isEqualTo(201);
        assertThat((String) response.read("$.market")).isEqualTo("CO");
        assertThat((String) response.read("$.sellerCountry")).isEqualTo("CN");
    }

    // Requirement: Buyer identification

    @Test
    void buyerHeaderMissing() throws Exception {
        assertThat(post(null, body("CO", "COP", "K-1", line("I-100", 1))).status()).isEqualTo(400);
    }

    // Requirement: Request shape validation

    @Test
    void emptyLines() throws Exception {
        String buyer = newBuyer();
        assertThat(post(buyer, body("CO", "COP", "K-1", "")).status()).isEqualTo(400);
        assertThat(ordersOf(buyer)).isZero();
    }

    @Test
    void nonPositiveQuantity() throws Exception {
        String buyer = newBuyer();
        Response response = post(buyer, body("CO", "COP", "K-1", line("I-100", 0)));

        assertThat(response.status()).isEqualTo(400);
        assertThat((String) response.read("$.errors[0].field")).isEqualTo("lines[0].quantity");
        assertThat(ordersOf(buyer)).isZero();
    }

    @Test
    void sameItemInTwoLines() throws Exception {
        Response response = post(newBuyer(), body("CO", "COP", "K-1", line("I-100", 1) + "," + line("I-100", 2)));

        assertThat(response.status()).isEqualTo(400);
        assertThat((String) response.read("$.detail")).contains("I-100");
    }

    @Test
    void unknownCurrencyCode() throws Exception {
        assertThat(post(newBuyer(), body("CO", "XYZ", "K-1", line("I-100", 1))).status()).isEqualTo(400);
    }

    // Requirement: Supported market and matching currency

    @Test
    void marketNotSupported() throws Exception {
        Response response = post(newBuyer(), body("JP", "JPY", "K-1", line("I-100", 1)));

        assertThat(response.status()).isEqualTo(422);
        assertThat((String) response.read("$.market")).isEqualTo("JP");
    }

    @Test
    void currencyDoesNotMatchMarket() throws Exception {
        String buyer = newBuyer();
        Response response = post(buyer, body("CO", "USD", "K-1", line("I-100", 1)));

        assertThat(response.status()).isEqualTo(422);
        assertThat((String) response.read("$.market")).isEqualTo("CO");
        assertThat((String) response.read("$.requestedCurrency")).isEqualTo("USD");
        assertThat(ordersOf(buyer)).isZero();
    }

    @Test
    void twoMarketsSharingACurrency() throws Exception {
        Response response = post(newBuyer(), body("PA", "USD", "K-1", line("I-100", 1)));

        assertThat(response.status()).isEqualTo(201);
        assertThat((String) response.read("$.market")).isEqualTo("PA");
        assertThat((String) response.read("$.buyerTotal.amount")).isEqualTo("10.50");
        assertThat((Object) response.read("$.lines[0].unitPrice.fx")).isNull();
    }

    // Requirement: Items must be available in the market

    @Test
    void itemNotOfferedInTheMarket() throws Exception {
        Response response = post(newBuyer(), body("BR", "BRL", "K-1", line("I-100", 1)));

        assertThat(response.status()).isEqualTo(422);
        assertThat((List<String>) response.read("$.itemIds")).containsExactly("I-100");
        assertThat((String) response.read("$.market")).isEqualTo("BR");
    }

    @Test
    void unknownItem() throws Exception {
        Response response = post(newBuyer(), body("CO", "COP", "K-1", line("I-999", 1)));

        assertThat(response.status()).isEqualTo(422);
        assertThat((List<String>) response.read("$.itemIds")).containsExactly("I-999");
    }

    // Requirement: One seller per order

    @Test
    void itemsFromDifferentSellers() throws Exception {
        String buyer = newBuyer();
        Response response = post(buyer, body("CO", "COP", "K-1", line("I-100", 1) + "," + line("I-300", 1)));

        assertThat(response.status()).isEqualTo(422);
        assertThat((List<String>) response.read("$.sellerIds")).containsExactly("S-1", "S-2");
        assertThat(ordersOf(buyer)).isZero();
    }

    // Requirement: Commercial conditions copied at purchase time

    @Test
    void snapshotRecorded() throws Exception {
        Response response = post(newBuyer(), body("CO", "COP", "K-1", line("I-100", 1)));

        assertThat(response.status()).isEqualTo(201);
        assertThat((String) response.read("$.lines[0].userProductId")).isEqualTo("UP-1");
        assertThat((String) response.read("$.lines[0].title")).isEqualTo("Blender X 110V");
        assertThat((String) response.read("$.lines[0].unitPrice.local.amount")).isEqualTo("41390.00");
        assertThat((String) response.read("$.lines[0].unitPrice.local.currency")).isEqualTo("COP");
        assertThat((String) response.read("$.lines[0].unitPrice.reference.amount")).isEqualTo("10.00");
        assertThat((String) response.read("$.lines[0].unitPrice.reference.currency")).isEqualTo("USD");
        assertThat((String) response.read("$.lines[0].unitPrice.fx.rate")).isEqualTo("4139.00");
        List<String> decimals = new ArrayList<>(response.json().read("$..amount"));
        decimals.addAll(response.json().read("$..rate"));
        assertThat(decimals).isNotEmpty().allMatch(value -> value.matches("\\d+(\\.\\d+)?"));
        assertThat((String) response.read("$.lines[0].unitPrice.fx.asOf")).isEqualTo("2026-12-17T14:00:00Z");
        assertThat((String) response.read("$.lines[0].unitPrice.fx.source")).isEqualTo("seed-pricing");
        assertThat((String) response.read("$.lines[0].warranty.type")).isEqualTo("SELLER");
        assertThat((Integer) response.read("$.lines[0].warranty.duration.value")).isEqualTo(12);
        assertThat((String) response.read("$.lines[0].warranty.duration.unit")).isEqualTo("MONTHS");
        assertThat((String) response.read("$.sellerCountry")).isEqualTo("CN");
    }

    @Test
    void itemChangesAfterPurchase() throws Exception {
        String buyer = newBuyer();
        String request = body("CO", "COP", "K-REPRICE", line("I-200", 1));
        assertThat(post(buyer, request).status()).isEqualTo(201);

        repricingItemCatalog.reprice("I-200", "CO", Money.of("42000", java.util.Currency.getInstance("COP")));
        Response retry = post(buyer, request);

        assertThat(retry.status()).isEqualTo(200);
        assertThat((String) retry.read("$.lines[0].unitPrice.local.amount")).isEqualTo("20600.00");
    }

    @Test
    void itemWithoutWarranty() throws Exception {
        Response response = post(newBuyer(), body("CO", "COP", "K-1", line("I-200", 1)));

        assertThat(response.status()).isEqualTo(201);
        assertThat((Object) response.read("$.lines[0].warranty")).isNull();
    }

    // Requirement: Totals computed by the service

    @Test
    void totalsForSeveralLines() throws Exception {
        Response response = post(newBuyer(), body("CO", "COP", "K-1", line("I-100", 2) + "," + line("I-200", 1)));

        assertThat((String) response.read("$.buyerTotal.amount")).isEqualTo("103380.00");
        assertThat((String) response.read("$.buyerTotal.currency")).isEqualTo("COP");
        assertThat((String) response.read("$.sellerTotal.amount")).isEqualTo("25.00");
        assertThat((String) response.read("$.sellerTotal.currency")).isEqualTo("USD");
    }

    @Test
    void linesWithDifferentReferenceCurrencies() throws Exception {
        String buyer = newBuyer();
        Response response = post(buyer, body("CO", "COP", "K-1", line("I-100", 1) + "," + line("I-400", 1)));

        assertThat(response.status()).isEqualTo(422);
        assertThat((List<String>) response.read("$.currencies")).containsExactly("EUR", "USD");
        assertThat(ordersOf(buyer)).isZero();
    }

    // Requirement: Idempotent creation

    @Test
    void retryWithTheSameContent() throws Exception {
        String buyer = newBuyer();
        String request = body("CO", "COP", "K-1", line("I-100", 2));
        Response first = post(buyer, request);

        Response retry = post(buyer, request);

        assertThat(retry.status()).isEqualTo(200);
        assertThat((String) retry.read("$.orderId")).isEqualTo(first.read("$.orderId"));
        assertThat(ordersOf(buyer)).isEqualTo(1);
    }

    @Test
    void sameKeyWithDifferentContent() throws Exception {
        String buyer = newBuyer();
        post(buyer, body("CO", "COP", "K-1", line("I-100", 2)));

        Response response = post(buyer, body("CO", "COP", "K-1", line("I-100", 3)));

        assertThat(response.status()).isEqualTo(409);
        assertThat((String) response.read("$.idempotencyKey")).isEqualTo("K-1");
        assertThat(ordersOf(buyer)).isEqualTo(1);
    }

    @Test
    void sameKeyFromAnotherBuyer() throws Exception {
        String key = "K-" + UUID.randomUUID();
        String first = newBuyer();
        String second = newBuyer();
        post(first, body("CO", "COP", key, line("I-100", 1)));

        Response response = post(second, body("CO", "COP", key, line("I-100", 1)));

        assertThat(response.status()).isEqualTo(201);
        assertThat((String) response.read("$.buyerId")).isEqualTo(second);
    }

    @Test
    void concurrentRetries() throws Exception {
        String buyer = newBuyer();
        String request = body("CO", "COP", "K-1", line("I-100", 1));
        CountDownLatch start = new CountDownLatch(1);
        Callable<Response> send = () -> {
            start.await();
            return post(buyer, request);
        };

        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(send);
            var b = executor.submit(send);
            start.countDown();
            Response first = a.get();
            Response second = b.get();

            assertThat(List.of(first.status(), second.status())).allMatch(status -> status == 200 || status == 201)
                    .contains(201);
            assertThat((String) first.read("$.orderId")).isEqualTo(second.read("$.orderId"));
        }
        assertThat(ordersOf(buyer)).isEqualTo(1);
    }
}
