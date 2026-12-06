package com.bookworm.bookstore.support;

import com.bookworm.bookstore.common.pricing.StorePolicySnapshot;

import java.math.BigDecimal;

/** The seeded default policy as a snapshot, for unit tests that do not load Spring. */
public final class TestPolicies {

    private TestPolicies() {
    }

    public static StorePolicySnapshot defaultPolicy() {
        return new StorePolicySnapshot(1L, 48, 7, new BigDecimal("499.00"), new BigDecimal("5.00"),
                new BigDecimal("30.00"), new BigDecimal("50.00"), new BigDecimal("80.00"), "560001",
                1, new BigDecimal("1.00"), 20, 50, 10);
    }
}
