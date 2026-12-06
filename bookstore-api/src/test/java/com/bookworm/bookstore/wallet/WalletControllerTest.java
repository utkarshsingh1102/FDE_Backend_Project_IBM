package com.bookworm.bookstore.wallet;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.common.events.OrderPlacedEvent;
import com.bookworm.bookstore.common.events.OrderStatusChangedEvent;
import com.bookworm.bookstore.common.events.UserRegisteredEvent;
import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.payment.Wp7Fixtures;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.MutableClock;
import com.bookworm.bookstore.support.SeedData;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.wallet.repository.WalletRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static com.bookworm.bookstore.support.AuthSupport.asCustomer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-WAL-01 (+ the gift point listeners). Registration is simulated by publishing {@link UserRegisteredEvent}. */
@IntegrationTest
@Transactional
class WalletControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired EntityManager em;
    @Autowired PolicyProvider policyProvider;
    @Autowired WalletRepository walletRepository;
    @Autowired ApplicationEventPublisher publisher;
    @Autowired MutableClock clock;

    Wp7Fixtures fixtures;
    User user;

    @BeforeEach
    void setUp() {
        fixtures = new Wp7Fixtures(em, policyProvider);
        user = fixtures.newUser();
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private void topUp(String amount) throws Exception {
        mockMvc.perform(post("/api/v1/wallet/top-up").with(asCustomer(user.getId()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":" + amount + "}"))
                .andExpect(status().isOk());
    }

    @Test
    void registeredUserGetsEmptyWalletWithWelcomeBonus() throws Exception {
        publisher.publishEvent(new UserRegisteredEvent(user.getId()));
        publisher.publishEvent(new UserRegisteredEvent(user.getId())); // idempotent

        mockMvc.perform(get("/api/v1/wallet").with(asCustomer(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0.00))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.giftPoints").value(50))
                .andExpect(jsonPath("$.pointValue").value(1.00))
                .andExpect(jsonPath("$.giftPointsValue").value(50.00))
                .andExpect(jsonPath("$.updatedAt").isString());

        mockMvc.perform(get("/api/v1/wallet/points/transactions").with(asCustomer(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].type").value("WELCOME_BONUS"))
                .andExpect(jsonPath("$.content[0].points").value(50))
                .andExpect(jsonPath("$.content[0].balanceAfter").value(50))
                .andExpect(jsonPath("$.content[0].orderId").doesNotExist())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void walletIsCreatedLazilyForLegacyUsers() throws Exception {
        assertThat(walletRepository.findByUserId(user.getId())).isEmpty();
        mockMvc.perform(get("/api/v1/wallet").with(asCustomer(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0.0))
                .andExpect(jsonPath("$.giftPoints").value(0));
        assertThat(walletRepository.findByUserId(user.getId())).isPresent();
        mockMvc.perform(get("/api/v1/wallet/transactions").with(asCustomer(fixtures.newUser().getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void topUpCreditsBalanceAndWritesLedgerRow() throws Exception {
        mockMvc.perform(post("/api/v1/wallet/top-up").with(asCustomer(user.getId()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":500.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(500.00));
        mockMvc.perform(get("/api/v1/wallet/transactions").with(asCustomer(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].type").value("TOP_UP"))
                .andExpect(jsonPath("$.content[0].amount").value(500.00))
                .andExpect(jsonPath("$.content[0].balanceAfter").value(500.00))
                .andExpect(jsonPath("$.content[0].createdAt").isString());
    }

    @Test
    void topUpOutOfRangeIs400() throws Exception {
        for (String amount : new String[] {"0", "0.99", "50000.01", "-5", "10.555"}) {
            mockMvc.perform(post("/api/v1/wallet/top-up").with(asCustomer(user.getId()))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":" + amount + "}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[0].field").value("amount"));
        }
        topUp("50000.00");
    }

    @Test
    void ledgerIsPaginatedNewestFirst() throws Exception {
        topUp("100");
        topUp("200");
        topUp("300");
        mockMvc.perform(get("/api/v1/wallet/transactions").param("page", "0").param("size", "2")
                        .with(asCustomer(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].amount").value(300.00))
                .andExpect(jsonPath("$.content[0].balanceAfter").value(600.00))
                .andExpect(jsonPath("$.content[1].balanceAfter").value(300.00))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false));
        mockMvc.perform(get("/api/v1/wallet/transactions").param("page", "1").param("size", "2")
                        .with(asCustomer(user.getId())))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].balanceAfter").value(100.00));
    }

    @Test
    void guestIs401() throws Exception {
        mockMvc.perform(get("/api/v1/wallet"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void pointsFollowOrderLifecycle() throws Exception {
        publisher.publishEvent(new UserRegisteredEvent(user.getId()));      // 50
        Book joy = fixtures.book(SeedData.JOY_OF_MINIMALISM_SLUG);
        Order order = fixtures.order(user, joy, "417.90");
        order.setPointsRedeemed(50);
        order.setPointsEarned(4);
        em.flush();

        publisher.publishEvent(new OrderPlacedEvent(order.getId(), user.getId(), null, BigDecimal.ZERO, 50));
        assertThat(points()).isZero();
        publisher.publishEvent(new OrderStatusChangedEvent(order.getId(), user.getId(),
                OrderStatus.PENDING_PAYMENT, OrderStatus.CONFIRMED, clock.instant()));
        assertThat(points()).isEqualTo(4);
        publisher.publishEvent(new OrderStatusChangedEvent(order.getId(), user.getId(),
                OrderStatus.CONFIRMED, OrderStatus.CANCELLED, clock.instant()));
        assertThat(points()).isEqualTo(50);

        mockMvc.perform(get("/api/v1/wallet/points/transactions").with(asCustomer(user.getId())))
                .andExpect(jsonPath("$.content", hasSize(5)))
                .andExpect(jsonPath("$.content[0].type").value("REVERSAL"))
                .andExpect(jsonPath("$.content[0].points").value(-4))
                .andExpect(jsonPath("$.content[0].balanceAfter").value(50))
                .andExpect(jsonPath("$.content[1].type").value("RESTORE"))
                .andExpect(jsonPath("$.content[1].points").value(50))
                .andExpect(jsonPath("$.content[1].balanceAfter").value(54))
                .andExpect(jsonPath("$.content[2].type").value("EARN"))
                .andExpect(jsonPath("$.content[3].type").value("REDEEM"))
                .andExpect(jsonPath("$.content[3].orderId").value(order.getId()))
                .andExpect(jsonPath("$.content[4].type").value("WELCOME_BONUS"));
    }

    @Test
    void cancellingUnpaidOrderRestoresWithoutReversal() {
        publisher.publishEvent(new UserRegisteredEvent(user.getId()));
        Order order = fixtures.order(user, fixtures.book(SeedData.JOY_OF_MINIMALISM_SLUG), "200.00");
        order.setPointsRedeemed(20);
        em.flush();
        publisher.publishEvent(new OrderPlacedEvent(order.getId(), user.getId(), null, BigDecimal.ZERO, 20));
        assertThat(points()).isEqualTo(30);
        publisher.publishEvent(new OrderStatusChangedEvent(order.getId(), user.getId(),
                OrderStatus.PENDING_PAYMENT, OrderStatus.CANCELLED, clock.instant()));
        assertThat(points()).isEqualTo(50);
    }

    @Test
    void redeemingMoreThanBalanceRejectsOrderPlacement() {
        publisher.publishEvent(new UserRegisteredEvent(user.getId()));
        Order order = fixtures.order(user, fixtures.book(SeedData.JOY_OF_MINIMALISM_SLUG), "200.00");
        assertThatThrownBy(() -> publisher.publishEvent(
                new OrderPlacedEvent(order.getId(), user.getId(), null, BigDecimal.ZERO, 60)))
                .isInstanceOfSatisfying(BusinessRuleException.class, e ->
                        assertThat(e.getCode()).isEqualTo(ErrorCode.POINTS_INSUFFICIENT));
        assertThat(points()).isEqualTo(50);
    }

    private int points() {
        return walletRepository.findByUserId(user.getId()).orElseThrow().getGiftPoints();
    }
}
