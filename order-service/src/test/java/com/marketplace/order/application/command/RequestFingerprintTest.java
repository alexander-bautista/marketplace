package com.marketplace.order.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.IdempotencyKey;
import com.marketplace.order.domain.ItemId;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;

class RequestFingerprintTest {

    private static CreateOrderCommand command(String buyer, String key, List<CreateOrderCommand.Line> lines) {
        return new CreateOrderCommand(new BuyerId(buyer), new CountryCode("CO"), Currency.getInstance("COP"),
                new IdempotencyKey(key), lines);
    }

    private static CreateOrderCommand.Line line(String item, int quantity) {
        return new CreateOrderCommand.Line(new ItemId(item), quantity);
    }

    @Test
    void lineOrderDoesNotChangeTheFingerprint() {
        var a = command("B-1", "K-1", List.of(line("I-100", 2), line("I-200", 1)));
        var b = command("B-1", "K-1", List.of(line("I-200", 1), line("I-100", 2)));

        assertThat(RequestFingerprint.of(a)).isEqualTo(RequestFingerprint.of(b));
    }

    @Test
    void differentContentChangesTheFingerprint() {
        var a = command("B-1", "K-1", List.of(line("I-100", 2)));
        var b = command("B-1", "K-1", List.of(line("I-100", 3)));

        assertThat(RequestFingerprint.of(a)).isNotEqualTo(RequestFingerprint.of(b));
    }

    @Test
    void buyerAndKeyAreNotPartOfTheContent() {
        var a = command("B-1", "K-1", List.of(line("I-100", 2)));
        var b = command("B-2", "K-9", List.of(line("I-100", 2)));

        assertThat(RequestFingerprint.of(a)).isEqualTo(RequestFingerprint.of(b));
        assertThat(RequestFingerprint.of(a).value()).hasSize(64);
    }
}
