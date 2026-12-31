package com.marketplace.order.adapters.in.web;

import com.marketplace.order.application.query.Amount;
import com.marketplace.order.application.query.OrderDetail;
import com.marketplace.order.domain.ExchangeRate;
import com.marketplace.order.domain.Money;
import com.marketplace.order.domain.Order;
import com.marketplace.order.domain.OrderLine;
import com.marketplace.order.domain.Warranty;
import java.time.Instant;
import java.util.List;

/**
 * An order as returned by the API, the same after creating it (from the aggregate) and when reading it (from the read
 * model). Amounts and rates are {@link DecimalText} strings so clients never parse them as floats.
 */
record OrderResponse(
        String orderId,
        String status,
        String buyerId,
        String market,
        String currency,
        String sellerId,
        String sellerCountry,
        MoneyResponse buyerTotal,
        MoneyResponse sellerTotal,
        List<LineResponse> lines,
        Instant createdAt) {

    record MoneyResponse(String amount, String currency) {

        static MoneyResponse of(Money money) {
            return new MoneyResponse(DecimalText.of(money.amount()), money.currency().getCurrencyCode());
        }

        static MoneyResponse of(Amount amount) {
            return new MoneyResponse(DecimalText.of(amount.value()), amount.currency().getCurrencyCode());
        }
    }

    record FxResponse(String from, String to, String rate, Instant asOf, String source) {

        static FxResponse of(ExchangeRate fx) {
            return new FxResponse(fx.from().getCurrencyCode(), fx.to().getCurrencyCode(), DecimalText.of(fx.rate()),
                    fx.asOf(), fx.source());
        }

        static FxResponse of(OrderDetail.Fx fx) {
            return new FxResponse(fx.from().getCurrencyCode(), fx.to().getCurrencyCode(), DecimalText.of(fx.rate()),
                    fx.asOf(), fx.source());
        }
    }

    record PriceResponse(MoneyResponse local, MoneyResponse reference, FxResponse fx) {}

    record DurationResponse(int value, String unit) {}

    record WarrantyResponse(String type, DurationResponse duration) {

        static WarrantyResponse of(Warranty warranty) {
            return new WarrantyResponse(warranty.type().name(),
                    new DurationResponse(warranty.duration().value(), warranty.duration().unit().name()));
        }

        static WarrantyResponse of(OrderDetail.Warranty warranty) {
            return new WarrantyResponse(warranty.type(), new DurationResponse(warranty.duration(), warranty.unit()));
        }
    }

    record LineResponse(String itemId, String userProductId, String title, int quantity, PriceResponse unitPrice,
            WarrantyResponse warranty) {

        static LineResponse of(OrderLine line) {
            var price = line.unitPrice();
            return new LineResponse(line.itemId().value(), line.userProductId().value(), line.title(), line.quantity(),
                    new PriceResponse(MoneyResponse.of(price.local()), MoneyResponse.of(price.reference()),
                            price.fx().map(FxResponse::of).orElse(null)),
                    line.warranty().map(WarrantyResponse::of).orElse(null));
        }

        static LineResponse of(OrderDetail.Line line) {
            return new LineResponse(line.itemId(), line.userProductId(), line.title(), line.quantity(),
                    new PriceResponse(MoneyResponse.of(line.localPrice()), MoneyResponse.of(line.referencePrice()),
                            line.fx().map(FxResponse::of).orElse(null)),
                    line.warranty().map(WarrantyResponse::of).orElse(null));
        }
    }

    static OrderResponse of(Order order) {
        return new OrderResponse(order.id().toString(), order.status().name(), order.buyerId().value(),
                order.market().code().value(), order.currency().getCurrencyCode(), order.sellerId().value(),
                order.sellerCountry().value(), MoneyResponse.of(order.buyerTotal()),
                MoneyResponse.of(order.sellerTotal()), order.lines().stream().map(LineResponse::of).toList(),
                order.createdAt());
    }

    static OrderResponse of(OrderDetail order) {
        return new OrderResponse(order.orderId().toString(), order.status(), order.buyerId().value(),
                order.market().value(), order.currency().getCurrencyCode(), order.sellerId(),
                order.sellerCountry().value(), MoneyResponse.of(order.buyerTotal()),
                MoneyResponse.of(order.sellerTotal()), order.lines().stream().map(LineResponse::of).toList(),
                order.createdAt());
    }
}
