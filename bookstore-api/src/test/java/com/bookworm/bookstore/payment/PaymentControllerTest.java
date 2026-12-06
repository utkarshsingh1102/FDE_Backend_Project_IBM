package com.bookworm.bookstore.payment;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.common.events.OrderStatusChangedEvent;
import com.bookworm.bookstore.common.events.PaymentSucceededEvent;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.payment.domain.Payment;
import com.bookworm.bookstore.payment.domain.PaymentStatus;
import com.bookworm.bookstore.payment.repository.PaymentRepository;
import com.bookworm.bookstore.support.IntegrationTest;
import com.bookworm.bookstore.support.MutableClock;
import com.bookworm.bookstore.support.SeedData;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.wallet.repository.WalletRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static com.bookworm.bookstore.support.AuthSupport.asCustomer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** IT-PAY-01. Orders are created directly through JPA (WP6 may be absent); success is asserted via the event. */
@IntegrationTest
@Transactional
@RecordApplicationEvents
class PaymentControllerTest {

    static final String GOOD_CARD = """
            {"card":{"cardNumber":"4111111111111111","nameOnCard":"Riya Sharma","expiry":"08/2029","cvv":"123"}}""";
    static final String DECLINED_CARD = """
            {"card":{"cardNumber":"4000000000000002","nameOnCard":"Riya Sharma","expiry":"08/2029","cvv":"123"}}""";

    @Autowired MockMvc mockMvc;
    @Autowired EntityManager em;
    @Autowired PolicyProvider policyProvider;
    @Autowired PaymentRepository paymentRepository;
    @Autowired WalletRepository walletRepository;
    @Autowired ApplicationEventPublisher publisher;
    @Autowired ApplicationEvents events;
    @Autowired MutableClock clock;

    Wp7Fixtures fixtures;
    User user;
    Book joy;
    Order order;

    @BeforeEach
    void setUp() {
        fixtures = new Wp7Fixtures(em, policyProvider);
        user = fixtures.newUser();
        joy = fixtures.book(SeedData.JOY_OF_MINIMALISM_SLUG);
        order = fixtures.order(user, joy, "417.90");
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private ResultActions initiate(Long orderId, String method, Long userId) throws Exception {
        return mockMvc.perform(post("/api/v1/payments").with(asCustomer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + orderId + ",\"method\":\"" + method + "\"}"));
    }

    private Long initiateId(String method) throws Exception {
        String json = initiate(order.getId(), method, user.getId()).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private ResultActions complete(Long paymentId, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/payments/{id}/complete", paymentId).with(asCustomer(user.getId()))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void initiateReturns201WithPayableAmount() throws Exception {
        initiate(order.getId(), "CREDIT_CARD", user.getId())
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern(".*/api/v1/payments/\\d+$")))
                .andExpect(jsonPath("$.status").value("INITIATED"))
                .andExpect(jsonPath("$.amount").value(417.90))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.orderId").value(order.getId()))
                .andExpect(jsonPath("$.orderNumber").value(order.getOrderNumber()))
                .andExpect(jsonPath("$.method").value("CREDIT_CARD"))
                .andExpect(jsonPath("$.transactionRef").value(matchesPattern("TXN[A-Z0-9]{12}")))
                .andExpect(jsonPath("$.initiatedAt").value("2026-12-07T04:30:00Z"))
                .andExpect(jsonPath("$.completedAt").doesNotExist())
                .andExpect(jsonPath("$.refunds", hasSize(0)));
    }

    @Test
    void initiateForConfirmedOrderIs422() throws Exception {
        fixtures.setStatus(order, OrderStatus.CONFIRMED);
        initiate(order.getId(), "UPI", user.getId())
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_STATE"));
    }

    @Test
    void initiateForOtherUsersOrderIs404AndGuestIs401() throws Exception {
        User other = fixtures.newUser();
        initiate(order.getId(), "UPI", other.getId())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":" + order.getId() + ",\"method\":\"UPI\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void initiateWithoutMethodIs400() throws Exception {
        mockMvc.perform(post("/api/v1/payments").with(asCustomer(user.getId()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"orderId\":" + order.getId() + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void cardSuccessStoresOnlyMaskedDataAndPublishesEvent() throws Exception {
        Long paymentId = initiateId("CREDIT_CARD");
        complete(paymentId, GOOD_CARD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.maskedCard").value("XXXX-XXXX-XXXX-1111"))
                .andExpect(jsonPath("$.cardNetwork").value("VISA"))
                .andExpect(jsonPath("$.failureReason").doesNotExist())
                .andExpect(jsonPath("$.completedAt").value("2026-12-07T04:30:00Z"));

        List<PaymentSucceededEvent> succeeded = events.stream(PaymentSucceededEvent.class).toList();
        assertThat(succeeded).hasSize(1);
        assertThat(succeeded.get(0).paymentId()).isEqualTo(paymentId);
        assertThat(succeeded.get(0).orderId()).isEqualTo(order.getId());
        assertThat(succeeded.get(0).userId()).isEqualTo(user.getId());
        assertThat(succeeded.get(0).amount()).isEqualByComparingTo("417.90");

        Payment stored = paymentRepository.findById(paymentId).orElseThrow();
        assertThat(stored.getCardLast4()).isEqualTo("1111");
        assertThat(stored.getCardHolderName()).isEqualTo("Riya Sharma");
        Number panHits = (Number) em.createNativeQuery("""
                select count(*) from payments where masked_card like '%4111111111111111%'
                 or card_holder_name like '%4111111111111111%' or upi_id_masked like '%4111111111111111%'
                 or failure_reason like '%4111111111111111%'""").getSingleResult();
        assertThat(panHits.longValue()).isZero();
    }

    @Test
    void declinedCardFailsAndOrderCanBePaidAgain() throws Exception {
        Long paymentId = initiateId("DEBIT_CARD");
        complete(paymentId, DECLINED_CARD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("Card declined by issuer"))
                .andExpect(jsonPath("$.maskedCard").value("XXXX-XXXX-XXXX-0002"));
        assertThat(events.stream(PaymentSucceededEvent.class)).isEmpty();
        em.refresh(order);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        initiate(order.getId(), "CREDIT_CARD", user.getId()).andExpect(status().isCreated());
    }

    @Test
    void invalidLuhnIs400OnCardNumber() throws Exception {
        Long paymentId = initiateId("CREDIT_CARD");
        complete(paymentId, GOOD_CARD.replace("4111111111111111", "4111111111111112"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("card.cardNumber"));
        assertThat(paymentRepository.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.INITIATED);
    }

    @Test
    void expiredCardIs400OnExpiry() throws Exception {
        Long paymentId = initiateId("CREDIT_CARD");
        complete(paymentId, GOOD_CARD.replace("08/2029", "11/2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("card.expiry"));
        complete(paymentId, GOOD_CARD.replace("08/2029", "12/2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
    }

    @Test
    void malformedCardFieldsAre400() throws Exception {
        Long paymentId = initiateId("CREDIT_CARD");
        complete(paymentId, GOOD_CARD.replace("\"123\"", "\"12\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("card.cvv"));
    }

    @Test
    void missingCardDetailsIs422() throws Exception {
        Long paymentId = initiateId("CREDIT_CARD");
        complete(paymentId, "{}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PAYMENT_METHOD_DETAILS_REQUIRED"));
        Long upiPayment = initiateId("UPI");
        complete(upiPayment, GOOD_CARD)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PAYMENT_METHOD_DETAILS_REQUIRED"));
    }

    @Test
    void upiSuccessMasksIdAndFailPrefixIsDeclined() throws Exception {
        Long failing = initiateId("UPI");
        complete(failing, "{\"upiId\":\"fail@upi\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("UPI request declined"));

        Long ok = initiateId("UPI");
        complete(ok, "{\"upiId\":\"riya@okaxis\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.upiIdMasked").value("ri****@okaxis"))
                .andExpect(jsonPath("$.maskedCard").doesNotExist());
    }

    @Test
    void invalidUpiIdIs400() throws Exception {
        Long paymentId = initiateId("UPI");
        complete(paymentId, "{\"upiId\":\"not-a-upi\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("upiId"));
    }

    @Test
    void completingTwiceIs409() throws Exception {
        Long paymentId = initiateId("CREDIT_CARD");
        complete(paymentId, DECLINED_CARD).andExpect(status().isOk());
        complete(paymentId, GOOD_CARD)
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("PAYMENT_ALREADY_COMPLETED"));
    }

    @Test
    void otherUsersPaymentIs404() throws Exception {
        Long paymentId = initiateId("UPI");
        User other = fixtures.newUser();
        mockMvc.perform(get("/api/v1/payments/{id}", paymentId).with(asCustomer(other.getId())))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/payments/{id}/complete", paymentId).with(asCustomer(other.getId()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"upiId\":\"riya@okaxis\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/orders/{id}/payments", order.getId()).with(asCustomer(other.getId())))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/payments/{id}", paymentId).with(asCustomer(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(paymentId));
    }

    @Test
    void orderPaymentsListedNewestFirst() throws Exception {
        Long first = initiateId("CREDIT_CARD");
        complete(first, DECLINED_CARD).andExpect(status().isOk());
        clock.advance(java.time.Duration.ofMinutes(1));
        Long second = initiateId("UPI");
        mockMvc.perform(get("/api/v1/orders/{id}/payments", order.getId()).with(asCustomer(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(second))
                .andExpect(jsonPath("$[0].status").value("INITIATED"))
                .andExpect(jsonPath("$[1].id").value(first))
                .andExpect(jsonPath("$[1].status").value("FAILED"));
    }

    @Test
    void walletPaymentDebitsAndCancellationRefundsToWallet() throws Exception {
        fixtures.walletWithBalance(user, "1000.00", 0);
        Long paymentId = initiateId("WALLET");
        complete(paymentId, "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
        assertThat(walletRepository.findByUserId(user.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo("582.10");
        mockMvc.perform(get("/api/v1/wallet/transactions").with(asCustomer(user.getId())))
                .andExpect(jsonPath("$.content[0].type").value("PAYMENT"))
                .andExpect(jsonPath("$.content[0].amount").value(-417.90))
                .andExpect(jsonPath("$.content[0].balanceAfter").value(582.10))
                .andExpect(jsonPath("$.content[0].reference").value(order.getOrderNumber()));

        publisher.publishEvent(new OrderStatusChangedEvent(order.getId(), user.getId(), OrderStatus.CONFIRMED,
                OrderStatus.CANCELLED, clock.instant()));

        assertThat(walletRepository.findByUserId(user.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo("1000.00");
        mockMvc.perform(get("/api/v1/payments/{id}", paymentId).with(asCustomer(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUNDED"))
                .andExpect(jsonPath("$.refunds", hasSize(1)))
                .andExpect(jsonPath("$.refunds[0].destination").value("WALLET"))
                .andExpect(jsonPath("$.refunds[0].amount").value(417.90))
                .andExpect(jsonPath("$.refunds[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.refunds[0].reason").value("Order cancelled"))
                .andExpect(jsonPath("$.refunds[0].refundRef").value(matchesPattern("RFD[A-Z0-9]{12}")));
    }

    @Test
    void walletWithInsufficientBalanceFailsWithoutDebit() throws Exception {
        fixtures.walletWithBalance(user, "100.00", 0);
        Long paymentId = initiateId("WALLET");
        complete(paymentId, "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("Insufficient wallet balance"));
        assertThat(walletRepository.findByUserId(user.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(events.stream(PaymentSucceededEvent.class)).isEmpty();
    }

    @Test
    void returnedCardOrderIsRefundedToOriginalMethod() throws Exception {
        Long paymentId = initiateId("CREDIT_CARD");
        complete(paymentId, GOOD_CARD).andExpect(status().isOk());
        publisher.publishEvent(new OrderStatusChangedEvent(order.getId(), user.getId(),
                OrderStatus.RETURN_REQUESTED, OrderStatus.RETURNED, clock.instant()));
        mockMvc.perform(get("/api/v1/orders/{id}/payments", order.getId()).with(asCustomer(user.getId())))
                .andExpect(jsonPath("$[0].status").value("REFUNDED"))
                .andExpect(jsonPath("$[0].refunds[0].destination").value("ORIGINAL_METHOD"))
                .andExpect(jsonPath("$[0].refunds[0].reason").value("Order returned"));
    }

    @Test
    void cancellingUnpaidOrderCreatesNoRefund() throws Exception {
        Long paymentId = initiateId("UPI");
        publisher.publishEvent(new OrderStatusChangedEvent(order.getId(), user.getId(),
                OrderStatus.PENDING_PAYMENT, OrderStatus.CANCELLED, clock.instant()));
        assertThat(paymentRepository.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.INITIATED);
        mockMvc.perform(get("/api/v1/payments/{id}", paymentId).with(asCustomer(user.getId())))
                .andExpect(jsonPath("$.refunds", hasSize(0)))
                .andExpect(jsonPath("$.orderNumber", endsWith(order.getOrderNumber().substring(12))));
    }
}
