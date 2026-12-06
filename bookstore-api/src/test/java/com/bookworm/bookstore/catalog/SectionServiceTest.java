package com.bookworm.bookstore.catalog;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.catalog.service.SectionService;
import com.bookworm.bookstore.common.dto.BookSummaryResponse;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderItem;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.domain.ShippingAddress;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import com.bookworm.bookstore.store.repository.StoreRepository;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.MutableClock;
import com.bookworm.bookstore.support.SeedData;
import com.bookworm.bookstore.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** UT-CAT-01 — bestseller month boundary (Asia/Kolkata) and "paid orders only" ranking. */
@IntegrationTest
@Transactional
class SectionServiceTest {

    @Autowired SectionService sectionService;
    @Autowired OrderRepository orderRepository;
    @Autowired BookRepository bookRepository;
    @Autowired UserRepository userRepository;
    @Autowired StoreRepository storeRepository;
    @Autowired SeedLookup seed;
    @Autowired MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    @Test
    void orderConfirmedJustBeforeMonthStartIsExcluded() {
        saveOrder(OrderStatus.CONFIRMED, Instant.parse("2026-11-30T18:29:00Z"), "curtain-call", 5);
        assertThat(titles(sectionService.bestsellers(3))).doesNotContain("Curtain Call");
    }

    @Test
    void orderConfirmedJustAfterMonthStartIsIncludedAndRanksFirst() {
        saveOrder(OrderStatus.CONFIRMED, Instant.parse("2026-11-30T18:31:00Z"), "curtain-call", 5);
        List<BookSummaryResponse> result = sectionService.bestsellers(3);
        assertThat(titles(result)).first().isEqualTo("Curtain Call");
        // filled with all-time ranking, no duplicates
        assertThat(titles(result)).containsExactly("Curtain Call", "The Midnight Hour", "Beneath the Stars");
    }

    @Test
    void unpaidOrdersDoNotCount() {
        saveOrder(OrderStatus.PENDING_PAYMENT, Instant.parse("2026-12-03T05:00:00Z"), "curtain-call", 5);
        saveOrder(OrderStatus.CANCELLED, Instant.parse("2026-12-03T05:00:00Z"), "curtain-call", 5);
        assertThat(titles(sectionService.bestsellers(3))).doesNotContain("Curtain Call");
    }

    @Test
    void monthIsDerivedFromTheClock() {
        saveOrder(OrderStatus.DELIVERED, Instant.parse("2026-11-20T05:00:00Z"), "curtain-call", 5);
        assertThat(titles(sectionService.bestsellers(3))).doesNotContain("Curtain Call");
        clock.setInstant(Instant.parse("2026-11-25T05:00:00Z"));
        assertThat(titles(sectionService.bestsellers(3))).first().isEqualTo("Curtain Call");
    }

    private Order saveOrder(OrderStatus status, Instant confirmedAt, String bookSlug, int qty) {
        Book book = bookRepository.findById(seed.bookId(bookSlug)).orElseThrow();
        Order order = new Order();
        order.setOrderNumber("BW-TEST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        order.setUser(userRepository.findByEmailIgnoreCase(SeedData.READER_EMAIL).orElseThrow());
        order.setStore(storeRepository.findByIsDefaultTrue().orElseThrow());
        order.setStatus(status);
        order.setItemCount(qty);
        BigDecimal subtotal = book.getPrice().multiply(BigDecimal.valueOf(qty));
        order.setSubtotal(subtotal);
        order.setTaxableAmount(subtotal);
        order.setTaxRatePercent(new BigDecimal("5.00"));
        order.setTaxAmount(BigDecimal.ZERO);
        order.setDeliveryCharge(BigDecimal.ZERO);
        order.setTotalAmount(subtotal);
        ShippingAddress address = new ShippingAddress();
        address.setFirstName("Test");
        address.setLastName("Reader");
        address.setLine1("1 Test Street");
        address.setCity("Bengaluru");
        address.setState("Karnataka");
        address.setPincode("560001");
        address.setPhone("9876543210");
        order.setShippingAddress(address);
        order.setShippingZone(ShippingZone.LOCAL);
        order.setEstimatedDeliveryDate(LocalDate.of(2026, 12, 10));
        order.setPlacedAt(confirmedAt.minusSeconds(60));
        order.setConfirmedAt(confirmedAt);

        OrderItem item = new OrderItem();
        item.setOrder(order);
        item.setBook(book);
        item.setTitle(book.getTitle());
        item.setAuthorName(book.getAuthor().getName());
        item.setFormat(book.getFormat());
        item.setUnitPrice(book.getPrice());
        item.setQuantity(qty);
        item.setLineTotal(subtotal);
        order.setItems(new java.util.ArrayList<>(List.of(item)));
        return orderRepository.saveAndFlush(order);
    }

    private static List<String> titles(List<BookSummaryResponse> books) {
        return books.stream().map(BookSummaryResponse::title).toList();
    }
}
