package com.marketplace.order.adapters.in.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Body of {@code POST /orders}. It never carries amounts: prices come from the catalog. */
record CreateOrderRequest(
        @NotBlank @Pattern(regexp = "[A-Z]{2}", message = "must be an ISO 3166-1 alpha-2 code") String market,
        @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be an ISO 4217 code") String currency,
        @NotBlank @Size(max = 100) String idempotencyKey,
        @NotEmpty List<@Valid @NotNull Line> lines) {

    record Line(@NotBlank @Size(max = 100) String itemId, @NotNull @Positive Integer quantity) {}
}
