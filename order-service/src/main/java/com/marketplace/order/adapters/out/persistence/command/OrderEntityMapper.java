package com.marketplace.order.adapters.out.persistence.command;

import com.marketplace.order.application.command.RequestFingerprint;
import com.marketplace.order.application.command.port.StoredOrder;
import com.marketplace.order.domain.BuyerId;
import com.marketplace.order.domain.CountryCode;
import com.marketplace.order.domain.DurationUnit;
import com.marketplace.order.domain.ExchangeRate;
import com.marketplace.order.domain.IdempotencyKey;
import com.marketplace.order.domain.ItemId;
import com.marketplace.order.domain.Market;
import com.marketplace.order.domain.Money;
import com.marketplace.order.domain.Order;
import com.marketplace.order.domain.OrderId;
import com.marketplace.order.domain.OrderLine;
import com.marketplace.order.domain.OrderStatus;
import com.marketplace.order.domain.PriceSnapshot;
import com.marketplace.order.domain.SellerId;
import com.marketplace.order.domain.UserProductId;
import com.marketplace.order.domain.Warranty;
import com.marketplace.order.domain.WarrantyDuration;
import com.marketplace.order.domain.WarrantyType;
import java.util.Currency;
import java.util.List;
import java.util.Optional;

/** Maps between the order aggregate and its JPA entities. */
final class OrderEntityMapper {

    private OrderEntityMapper() {}

    static OrderEntity toEntity(Order order, RequestFingerprint fingerprint) {
        OrderEntity entity = new OrderEntity();
        entity.id = order.id().value();
        entity.buyerId = order.buyerId().value();
        entity.idempotencyKey = order.idempotencyKey().value();
        entity.requestFingerprint = fingerprint.value();
        entity.sellerId = order.sellerId().value();
        entity.sellerCountry = order.sellerCountry().value();
        entity.market = order.market().code().value();
        entity.currency = order.currency().getCurrencyCode();
        entity.status = order.status().name();
        entity.buyerTotalAmount = order.buyerTotal().amount();
        entity.buyerTotalCurrency = order.buyerTotal().currency().getCurrencyCode();
        entity.sellerTotalAmount = order.sellerTotal().amount();
        entity.sellerTotalCurrency = order.sellerTotal().currency().getCurrencyCode();
        entity.createdAt = order.createdAt();
        entity.updatedAt = order.updatedAt();
        List<OrderLine> lines = order.lines();
        for (int i = 0; i < lines.size(); i++) {
            entity.lines.add(toEntity(lines.get(i), i + 1, entity));
        }
        return entity;
    }

    private static OrderLineEntity toEntity(OrderLine line, int lineNumber, OrderEntity order) {
        OrderLineEntity entity = new OrderLineEntity();
        entity.id.lineNumber = lineNumber;
        entity.order = order;
        entity.itemId = line.itemId().value();
        entity.userProductId = line.userProductId().value();
        entity.title = line.title();
        entity.quantity = line.quantity();
        entity.localUnitAmount = line.unitPrice().local().amount();
        entity.localCurrency = line.unitPrice().local().currency().getCurrencyCode();
        entity.referenceUnitAmount = line.unitPrice().reference().amount();
        entity.referenceCurrency = line.unitPrice().reference().currency().getCurrencyCode();
        line.unitPrice().fx().ifPresent(fx -> {
            entity.fxFrom = fx.from().getCurrencyCode();
            entity.fxTo = fx.to().getCurrencyCode();
            entity.fxRate = fx.rate();
            entity.fxAsOf = fx.asOf();
            entity.fxSource = fx.source();
        });
        line.warranty().ifPresent(warranty -> {
            entity.warrantyType = warranty.type().name();
            entity.warrantyValue = warranty.duration().value();
            entity.warrantyUnit = warranty.duration().unit().name();
        });
        return entity;
    }

    static StoredOrder toStored(OrderEntity entity) {
        Order order = Order.restore(
                new OrderId(entity.id),
                new BuyerId(entity.buyerId),
                new Market(new CountryCode(entity.market), Currency.getInstance(entity.currency)),
                new IdempotencyKey(entity.idempotencyKey),
                new SellerId(entity.sellerId),
                new CountryCode(entity.sellerCountry),
                entity.lines.stream().map(OrderEntityMapper::toLine).toList(),
                OrderStatus.valueOf(entity.status),
                entity.version,
                entity.createdAt,
                entity.updatedAt);
        return new StoredOrder(order, new RequestFingerprint(entity.requestFingerprint));
    }

    private static OrderLine toLine(OrderLineEntity entity) {
        Money local = new Money(entity.localUnitAmount.stripTrailingZeros(), Currency.getInstance(entity.localCurrency));
        Money reference = new Money(entity.referenceUnitAmount.stripTrailingZeros(),
                Currency.getInstance(entity.referenceCurrency));
        Optional<ExchangeRate> fx = Optional.ofNullable(entity.fxRate)
                .map(rate -> new ExchangeRate(Currency.getInstance(entity.fxFrom), Currency.getInstance(entity.fxTo),
                        rate, entity.fxAsOf, entity.fxSource));
        Optional<Warranty> warranty = Optional.ofNullable(entity.warrantyType)
                .map(type -> new Warranty(WarrantyType.valueOf(type),
                        new WarrantyDuration(entity.warrantyValue, DurationUnit.valueOf(entity.warrantyUnit))));
        return new OrderLine(new ItemId(entity.itemId), new UserProductId(entity.userProductId), entity.title,
                entity.quantity, new PriceSnapshot(local, reference, fx), warranty);
    }
}
