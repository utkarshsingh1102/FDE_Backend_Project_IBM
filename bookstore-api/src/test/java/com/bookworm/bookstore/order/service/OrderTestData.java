package com.bookworm.bookstore.order.service;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderItem;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.user.domain.User;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;

/** In-memory orders for the WP6 unit tests. */
final class OrderTestData {

    static final Long ORDER_ID = 100L;
    static final Long USER_ID = 7L;
    static final Long BOOK_A = 1L;
    static final Long BOOK_B = 2L;

    private OrderTestData() {
    }

    /** Two lines (book A ×1, book B ×2), total 417.90. */
    static Order order(OrderStatus status, Instant placedAt) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", USER_ID);
        Order o = new Order();
        ReflectionTestUtils.setField(o, "id", ORDER_ID);
        o.setOrderNumber("BW-20261207-TEST01");
        o.setUser(user);
        o.setStatus(status);
        o.setSubtotal(new BigDecimal("548.00"));
        o.setTaxableAmount(new BigDecimal("398.00"));
        o.setTaxAmount(new BigDecimal("19.90"));
        o.setDeliveryCharge(new BigDecimal("0.00"));
        o.setTotalAmount(new BigDecimal("417.90"));
        o.setPlacedAt(placedAt);
        o.getItems().add(item(o, BOOK_A, 1));
        o.getItems().add(item(o, BOOK_B, 2));
        return o;
    }

    private static OrderItem item(Order o, Long bookId, int qty) {
        Book book = new Book();
        ReflectionTestUtils.setField(book, "id", bookId);
        book.setFormat(BookFormat.PAPERBACK);
        book.setDeliveryDays(3);
        OrderItem i = new OrderItem();
        i.setOrder(o);
        i.setBook(book);
        i.setQuantity(qty);
        i.setFormat(BookFormat.PAPERBACK);
        return i;
    }
}
