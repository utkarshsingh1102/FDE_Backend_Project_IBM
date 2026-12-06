package com.bookworm.bookstore.order;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.coupon.domain.Coupon;
import com.bookworm.bookstore.coupon.repository.CouponRepository;
import com.bookworm.bookstore.user.domain.Address;
import com.bookworm.bookstore.user.domain.Role;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.user.repository.AddressRepository;
import com.bookworm.bookstore.user.repository.UserRepository;
import com.bookworm.bookstore.wallet.domain.Wallet;
import com.bookworm.bookstore.wallet.repository.WalletRepository;
import com.bookworm.bookstore.common.events.PaymentSucceededEvent;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.payment.domain.Payment;
import com.bookworm.bookstore.payment.domain.PaymentMethod;
import com.bookworm.bookstore.payment.domain.PaymentStatus;
import com.bookworm.bookstore.payment.repository.PaymentRepository;
import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

import java.util.UUID;

/**
 * Test data for the WP5/WP6 integration tests. Writes go straight through repositories (no dependency on the
 * WP1 auth endpoints); callers run inside a test transaction so everything is rolled back.
 */
@Component
public class ShopFixtures {

    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final WalletRepository walletRepository;
    private final BookRepository bookRepository;
    private final CouponRepository couponRepository;
    private final EntityManager entityManager;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ShopFixtures(UserRepository userRepository, AddressRepository addressRepository,
                        WalletRepository walletRepository, BookRepository bookRepository,
                        CouponRepository couponRepository, EntityManager entityManager,
                        OrderRepository orderRepository, PaymentRepository paymentRepository,
                        ApplicationEventPublisher events, Clock clock) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.events = events;
        this.clock = clock;
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
        this.walletRepository = walletRepository;
        this.bookRepository = bookRepository;
        this.couponRepository = couponRepository;
        this.entityManager = entityManager;
    }

    /** A fresh CUSTOMER with a wallet holding {@code giftPoints}. */
    public Long newCustomer(int giftPoints) {
        User user = new User();
        user.setEmail("wp56-" + UUID.randomUUID() + "@example.com");
        user.setPasswordHash("$2a$10$notUsedForTheseTestsxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx");
        user.setFirstName("Test");
        user.setLastName("Shopper");
        user.setRole(Role.CUSTOMER);
        user.setEnabled(true);
        Long id = userRepository.saveAndFlush(user).getId();
        Wallet wallet = new Wallet();
        wallet.setUserId(id);
        wallet.setGiftPoints(giftPoints);
        walletRepository.saveAndFlush(wallet);
        return id;
    }

    public Long address(Long userId, String pincode) {
        Address a = new Address();
        a.setUser(userRepository.getReferenceById(userId));
        a.setFirstName("Test");
        a.setLastName("Shopper");
        a.setLine1("1 Test Street");
        a.setCity("Testcity");
        a.setState("Karnataka");
        a.setPincode(pincode);
        a.setCountry("India");
        a.setPhone("9876500000");
        return addressRepository.saveAndFlush(a).getId();
    }

    public Long userId(String email) {
        return userRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
    }

    public Long bookId(String slug) {
        return entityManager.createQuery("select b.id from Book b where b.slug = :slug", Long.class)
                .setParameter("slug", slug).getSingleResult();
    }

    public Book book(Long id) {
        flushAndClear();
        return bookRepository.findById(id).orElseThrow();
    }

    public int stock(Long bookId) {
        return book(bookId).getStockQuantity();
    }

    public int copiesSold(Long bookId) {
        return book(bookId).getCopiesSold();
    }

    public Coupon coupon(String code) {
        flushAndClear();
        return couponRepository.findByCodeIgnoreCase(code).orElseThrow();
    }

    public void setActive(Long bookId, boolean active) {
        Book b = book(bookId);
        b.setActive(active);
        bookRepository.saveAndFlush(b);
    }

    public void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    /**
     * Simulates WP7's successful payment: stores a SUCCESS payment row and publishes {@link PaymentSucceededEvent}
     * (the WP6 listener then confirms the order). Returns the transaction reference.
     */
    public String pay(Long orderId) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        Payment p = new Payment();
        p.setOrder(order);
        p.setUserId(order.getUser().getId());
        p.setMethod(PaymentMethod.UPI);
        p.setStatus(PaymentStatus.SUCCESS);
        p.setAmount(order.getTotalAmount());
        p.setTransactionRef("TXNTEST" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        p.setUpiIdMasked("te****@okaxis");
        p.setInitiatedAt(Instant.now(clock));
        p.setCompletedAt(Instant.now(clock));
        Payment saved = paymentRepository.saveAndFlush(p);
        events.publishEvent(new PaymentSucceededEvent(saved.getId(), orderId, order.getUser().getId(),
                order.getTotalAmount()));
        flushAndClear();
        return saved.getTransactionRef();
    }
}
