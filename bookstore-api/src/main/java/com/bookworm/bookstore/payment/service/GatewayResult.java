package com.bookworm.bookstore.payment.service;

/** Outcome of the simulated gateway: success, or a decline with a human-readable reason. */
public record GatewayResult(boolean success, String failureReason) {

    public static GatewayResult approved() {
        return new GatewayResult(true, null);
    }

    public static GatewayResult declined(String reason) {
        return new GatewayResult(false, reason);
    }
}
