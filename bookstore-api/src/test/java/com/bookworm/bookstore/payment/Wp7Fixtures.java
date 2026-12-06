package com.bookworm.bookstore.payment;

import com.bookworm.bookstore.cart.domain.Cart;
import com.bookworm.bookstore.cart.domain.CartItem;
import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.common.util.ReferenceGenerator;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderItem;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.domain.ShippingAddress;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.wallet.domain.Wallet;
import jakarta.persistence.EntityManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Test data for the WP7/WP8 integration tests, written directly through JPA (order placement belongs to WP6).
 * Use inside {@code @Transactional} tests so everything is rolled back.
 */
public final class Wp7Fixtures {

    private final EntityManager em;
    private final PolicyProvider policyProvider;

    public Wp7Fixtures(EntityManager em, PolicyProvider policyProvider) {
        this.em = em;
        this.policyProvider = policyProvider;
    }

    public User newUser() {
        User user = new User();
        user.setEmail("wp78-" + UUID.randomUUID() + "@example.com");
        user.setPasswordHash("$2a$10$abcdefghijklmnopqrstuuJ0123456789abcdefghijklmnopqrstu");
        user.setFirstName("Test");
        user.setLastName("User");
        em.persist(user);
        em.flush();
        return user;
    }

    public Book book(String slug) {
        return em.createQuery("select b from Book b where b.slug = :slug", Book.class)
                .setParameter("slug", slug)
                .getSingleResult();
    }

    public Wallet walletWithBalance(User user, String balance, int points) {
        Wallet wallet = new Wallet();
        wallet.setUserId(user.getId());
        wallet.setBalance(new BigDecimal(balance));
        wallet.setGiftPoints(points);
        em.persist(wallet);
        em.flush();
        return wallet;
    }

    /** One-line PENDING_PAYMENT order of {@code book} × 1 with the given total, delivered to {@code pincode}. */
    public Order order(User user, Book book, String total, String pincode, ShippingZone zone, LocalDate eta) {
        Order order = new Order();
        order.setOrderNumber(ReferenceGenerator.orderNumber(LocalDate.of(2026, 12, 7)));
        order.setUser(user);
        order.setStore(policyProvider.defaultStore());
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setItemCount(1);
        BigDecimal amount = new BigDecimal(total);
        order.setSubtotal(MoneyUtil.scale(book.getPrice()));
        order.setTaxableAmount(MoneyUtil.scale(book.getPrice()));
        order.setTaxRatePercent(new BigDecimal("5.00"));
        order.setTaxAmount(MoneyUtil.ZERO);
        order.setDeliveryCharge(MoneyUtil.scale(amount.subtract(book.getPrice()).max(BigDecimal.ZERO)));
        order.setTotalAmount(amount);
        ShippingAddress address = new ShippingAddress();
        address.setFirstName("Test");
        address.setLastName("User");
        address.setLine1("1 MG Road");
        address.setCity("Bengaluru");
        address.setState("Karnataka");
        address.setPincode(pincode);
        address.setCountry("India");
        address.setPhone("9876543210");
        order.setShippingAddress(address);
        order.setShippingZone(zone);
        order.setEstimatedDeliveryDate(eta);
        order.setPlacedAt(Instant.parse("2026-12-07T04:30:00Z"));
        OrderItem item = new OrderItem();
        item.setOrder(order);
        item.setBook(book);
        item.setTitle(book.getTitle());
        item.setAuthorName("Author");
        item.setFormat(book.getFormat());
        item.setUnitPrice(book.getPrice());
        item.setQuantity(1);
        item.setLineTotal(book.getPrice());
        order.getItems().add(item);
        em.persist(order);
        em.flush();
        return order;
    }

    public Order order(User user, Book book, String total) {
        return order(user, book, total, "560034", ShippingZone.LOCAL, LocalDate.of(2026, 12, 9));
    }

    public Cart cart(User user, Book book, int quantity) {
        Cart cart = new Cart();
        cart.setUser(user);
        CartItem item = new CartItem();
        item.setCart(cart);
        item.setBook(book);
        item.setQuantity(quantity);
        item.setAddedAt(Instant.parse("2026-12-07T04:30:00Z"));
        cart.getItems().add(item);
        em.persist(cart);
        em.flush();
        return cart;
    }

    public void setStatus(Order order, OrderStatus status) {
        order.setStatus(status);
        em.flush();
    }
}
