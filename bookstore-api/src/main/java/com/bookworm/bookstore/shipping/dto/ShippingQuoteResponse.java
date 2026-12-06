package com.bookworm.bookstore.shipping.dto;

import com.bookworm.bookstore.shipping.domain.ShippingZone;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ShippingQuoteResponse(String pincode, ShippingZone zone, BigDecimal subtotal, BigDecimal deliveryCharge,
                                    BigDecimal freeDeliveryThreshold, boolean freeDeliveryApplied,
                                    LocalDate estimatedDeliveryDate, int estimatedDays, String carrier) {
}
