package com.marketplace.order.application.command;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.stream.Collectors;

/**
 * SHA-256 of the canonical content of a create-order request (market, currency, lines sorted by item).
 * Tells a retry of the same request from a reused idempotency key.
 */
public record RequestFingerprint(String value) {

    public RequestFingerprint {
        if (value == null || value.length() != 64) {
            throw new IllegalArgumentException("fingerprint must be a 64-character SHA-256 hex string");
        }
    }

    public static RequestFingerprint of(CreateOrderCommand command) {
        String canonical = command.market() + "|" + command.currency().getCurrencyCode() + "|"
                + command.lines().stream()
                        .sorted(Comparator.comparing(line -> line.itemId().value()))
                        .map(line -> line.itemId().value() + "x" + line.quantity())
                        .collect(Collectors.joining(";"));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return new RequestFingerprint(HexFormat.of().formatHex(hash));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
