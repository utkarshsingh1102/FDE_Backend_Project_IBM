package com.bookworm.bookstore.common;

import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.catalog.repository.CategoryRepository;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.pricing.StorePolicySnapshot;
import com.bookworm.bookstore.coupon.repository.CouponRepository;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.MutableClock;
import com.bookworm.bookstore.support.SeedData;
import com.bookworm.bookstore.user.domain.Role;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.user.repository.UserRepository;
import com.bookworm.bookstore.wallet.repository.WalletRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.crypto.password.PasswordEncoder;

import javax.sql.DataSource;
import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class SeedDataTest {

    @Autowired BookRepository bookRepository;
    @Autowired CategoryRepository categoryRepository;
    @Autowired UserRepository userRepository;
    @Autowired CouponRepository couponRepository;
    @Autowired WalletRepository walletRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired PolicyProvider policyProvider;
    @Autowired DataSource dataSource;

    @Test
    void seedCountsAndLogins() {
        assertThat(bookRepository.count()).isEqualTo(SeedData.BOOK_COUNT);
        assertThat(categoryRepository.count()).isEqualTo(SeedData.CATEGORY_COUNT);
        assertThat(categoryRepository.findAllByOrderBySortOrderAscNameAsc()).hasSize(SeedData.CATEGORY_COUNT);

        User admin = userRepository.findByEmailIgnoreCase("ADMIN@bookworm.in").orElseThrow();
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(passwordEncoder.matches(SeedData.ADMIN_PASSWORD, admin.getPasswordHash())).isTrue();
        User reader = userRepository.findByEmailIgnoreCase(SeedData.READER_EMAIL).orElseThrow();
        assertThat(passwordEncoder.matches(SeedData.READER_PASSWORD, reader.getPasswordHash())).isTrue();
        assertThat(walletRepository.findByUserId(reader.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo("2000.00");
    }

    @Test
    void defaultPolicyAndCoupons() {
        StorePolicySnapshot p = policyProvider.current();
        assertThat(policyProvider.defaultStore().getCode()).isEqualTo(SeedData.DEFAULT_STORE_CODE);
        assertThat(p.cancellationWindowHours()).isEqualTo(48);
        assertThat(p.freeDeliveryThreshold()).isEqualByComparingTo("499.00");
        assertThat(p.taxRatePercent()).isEqualByComparingTo(new BigDecimal("5.00"));
        assertThat(p.warehousePincode()).isEqualTo("560001");

        assertThat(couponRepository.findAvailable(MutableClock.BASE))
                .extracting(c -> c.getCode())
                .contains(SeedData.COUPON_WELCOME100, SeedData.COUPON_READ10)
                .doesNotContain(SeedData.COUPON_EXPIRED50);
    }

    @Test
    void schemaAndDataScriptsAreIdempotent() {
        long books = bookRepository.count();
        long users = userRepository.count();
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
                new ClassPathResource("schema.sql"), new ClassPathResource("data.sql"));
        populator.execute(dataSource);
        assertThat(bookRepository.count()).isEqualTo(books);
        assertThat(userRepository.count()).isEqualTo(users);
    }
}
