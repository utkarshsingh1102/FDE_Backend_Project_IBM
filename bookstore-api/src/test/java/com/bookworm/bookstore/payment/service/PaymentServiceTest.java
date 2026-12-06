package com.bookworm.bookstore.payment.service;

import com.bookworm.bookstore.common.events.PaymentSucceededEvent;
import com.bookworm.bookstore.common.exception.ApiException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.RequestValidationException;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.payment.domain.Payment;
import com.bookworm.bookstore.payment.domain.PaymentMethod;
import com.bookworm.bookstore.payment.domain.PaymentStatus;
import com.bookworm.bookstore.payment.dto.CardDetailsRequest;
import com.bookworm.bookstore.payment.dto.CompletePaymentRequest;
import com.bookworm.bookstore.payment.dto.PaymentResponse;
import com.bookworm.bookstore.payment.repository.PaymentRepository;
import com.bookworm.bookstore.payment.repository.RefundRepository;
import com.bookworm.bookstore.wallet.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** UT-PAY-02 (FR-61, BR-PAY-2). */
class PaymentServiceTest {

    private static final Long USER = 7L;
    private static final Long PAYMENT = 70L;

    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final RefundRepository refundRepository = mock(RefundRepository.class);
    private final OrderRepository orderRepository = mock(OrderRepository.class);
    private final WalletService walletService = mock(WalletService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-07T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
    private final PaymentService service = new PaymentService(paymentRepository, refundRepository, orderRepository,
            new SimulatedPaymentGateway(), walletService, events, clock);

    private Order order;
    private Payment payment;

    @BeforeEach
    void setUp() {
        order = new Order();
        order.setOrderNumber("BW-20261207-ABC123");
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setTotalAmount(new BigDecimal("417.90"));
        payment = new Payment();
        payment.setOrder(order);
        payment.setUserId(USER);
        payment.setStatus(PaymentStatus.INITIATED);
        payment.setAmount(new BigDecimal("417.90"));
        when(paymentRepository.findByIdAndUserId(PAYMENT, USER)).thenReturn(Optional.of(payment));
        when(paymentRepository.findFirstByOrderIdAndStatusOrderByCompletedAtDesc(any(), any()))
                .thenReturn(Optional.empty());
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static CompletePaymentRequest card(String number, String expiry) {
        return new CompletePaymentRequest(new CardDetailsRequest(number, "Riya Sharma", expiry, "123"), null);
    }

    @Test
    void expiryBeforeCurrentMonthIs400OnCardExpiry() {
        payment.setMethod(PaymentMethod.CREDIT_CARD);
        assertThatThrownBy(() -> service.complete(USER, PAYMENT, card("4111111111111111", "11/2026")))
                .isInstanceOfSatisfying(RequestValidationException.class, e -> {
                    assertThat(e.getCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(e.getErrors()).extracting("field").containsExactly("card.expiry");
                });
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.INITIATED);
    }

    @Test
    void currentMonthExpiryIsAccepted() {
        payment.setMethod(PaymentMethod.CREDIT_CARD);
        PaymentResponse response = service.complete(USER, PAYMENT, card("4111111111111111", "12/2026"));
        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(response.maskedCard()).isEqualTo("XXXX-XXXX-XXXX-1111");
        assertThat(response.cardNetwork()).isEqualTo("VISA");
        assertThat(response.completedAt()).isEqualTo(Instant.parse("2026-12-07T04:30:00Z"));
        verify(events).publishEvent(any(PaymentSucceededEvent.class));
    }

    @Test
    void luhnFailureIs400OnCardNumber() {
        payment.setMethod(PaymentMethod.DEBIT_CARD);
        assertThatThrownBy(() -> service.complete(USER, PAYMENT, card("4111111111111112", "08/2029")))
                .isInstanceOfSatisfying(RequestValidationException.class, e ->
                        assertThat(e.getErrors()).extracting("field").containsExactly("card.cardNumber"));
    }

    @Test
    void missingCardForCreditCardIs422() {
        payment.setMethod(PaymentMethod.CREDIT_CARD);
        assertThatThrownBy(() -> service.complete(USER, PAYMENT, CompletePaymentRequest.empty()))
                .isInstanceOfSatisfying(ApiException.class, e ->
                        assertThat(e.getCode()).isEqualTo(ErrorCode.PAYMENT_METHOD_DETAILS_REQUIRED));
    }

    @Test
    void missingUpiIdIs422() {
        payment.setMethod(PaymentMethod.UPI);
        assertThatThrownBy(() -> service.complete(USER, PAYMENT, null))
                .isInstanceOfSatisfying(ApiException.class, e ->
                        assertThat(e.getCode()).isEqualTo(ErrorCode.PAYMENT_METHOD_DETAILS_REQUIRED));
    }

    @Test
    void completingTwiceIs409() {
        payment.setMethod(PaymentMethod.UPI);
        CompletePaymentRequest upi = new CompletePaymentRequest(null, "riya@okaxis");
        assertThat(service.complete(USER, PAYMENT, upi).status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThatThrownBy(() -> service.complete(USER, PAYMENT, upi))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getCode()).isEqualTo(ErrorCode.PAYMENT_ALREADY_COMPLETED);
                    assertThat(e.getStatus().value()).isEqualTo(409);
                });
    }

    @Test
    void completingForNonPendingOrderIs422() {
        payment.setMethod(PaymentMethod.UPI);
        order.setStatus(OrderStatus.CANCELLED);
        assertThatThrownBy(() -> service.complete(USER, PAYMENT, new CompletePaymentRequest(null, "riya@okaxis")))
                .isInstanceOfSatisfying(ApiException.class, e ->
                        assertThat(e.getCode()).isEqualTo(ErrorCode.INVALID_ORDER_STATE));
    }

    @Test
    void walletInsufficientFailsWithoutDebitOrEvent() {
        payment.setMethod(PaymentMethod.WALLET);
        when(walletService.debitForPayment(eq(USER), any(), any())).thenReturn(false);
        PaymentResponse response = service.complete(USER, PAYMENT, CompletePaymentRequest.empty());
        assertThat(response.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(response.failureReason()).isEqualTo("Insufficient wallet balance");
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void walletSufficientSucceeds() {
        payment.setMethod(PaymentMethod.WALLET);
        when(walletService.debitForPayment(USER, new BigDecimal("417.90"), "BW-20261207-ABC123")).thenReturn(true);
        assertThat(service.complete(USER, PAYMENT, CompletePaymentRequest.empty()).status())
                .isEqualTo(PaymentStatus.SUCCESS);
        verify(events).publishEvent(any(PaymentSucceededEvent.class));
    }

    @Test
    void unknownPaymentIs404() {
        when(paymentRepository.findByIdAndUserId(anyLong(), eq(99L))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.complete(99L, PAYMENT, CompletePaymentRequest.empty()))
                .isInstanceOfSatisfying(ApiException.class, e ->
                        assertThat(e.getCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }
}
