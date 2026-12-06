package com.bookworm.bookstore.wallet.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record WalletResponse(BigDecimal balance, String currency, int giftPoints, BigDecimal pointValue,
                             BigDecimal giftPointsValue, Instant updatedAt) {
}
