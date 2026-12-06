package com.bookworm.bookstore.payment.service;

import com.bookworm.bookstore.common.util.MaskingUtil;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * BR-PAY-1 simulated gateway (no external calls). Cards ending in {@code 0002} (e.g. 4000000000000002) are
 * declined; UPI ids starting with {@code fail} are declined; everything else is approved. Wallet balance checks
 * are done by {@code PaymentService} because they need the wallet.
 */
@Component
public class SimulatedPaymentGateway {

    public static final String CARD_DECLINED = "Card declined by issuer";
    public static final String UPI_DECLINED = "UPI request declined";
    public static final String WALLET_INSUFFICIENT = "Insufficient wallet balance";

    public GatewayResult chargeCard(String cardNumber) {
        String digits = MaskingUtil.digitsOnly(cardNumber);
        if (digits.endsWith("0002")) {
            return GatewayResult.declined(CARD_DECLINED);
        }
        return GatewayResult.approved();
    }

    public GatewayResult chargeUpi(String upiId) {
        if (upiId != null && upiId.trim().toLowerCase(Locale.ROOT).startsWith("fail")) {
            return GatewayResult.declined(UPI_DECLINED);
        }
        return GatewayResult.approved();
    }
}
