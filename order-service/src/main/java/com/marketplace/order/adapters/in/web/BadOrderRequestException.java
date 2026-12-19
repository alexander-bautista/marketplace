package com.marketplace.order.adapters.in.web;

/** A request whose shape is invalid in a way Bean Validation cannot express. Answered with 400. */
class BadOrderRequestException extends RuntimeException {

    BadOrderRequestException(String message) {
        super(message);
    }
}
