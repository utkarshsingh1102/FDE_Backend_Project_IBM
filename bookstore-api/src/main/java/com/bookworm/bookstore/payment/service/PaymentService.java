package com.bookworm.bookstore.payment.service;

import com.bookworm.bookstore.common.dto.FieldErrorResponse;
import com.bookworm.bookstore.common.events.PaymentSucceededEvent;
import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ConflictException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.exception.RequestValidationException;
import com.bookworm.bookstore.common.util.MaskingUtil;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.common.util.ReferenceGenerator;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.payment.domain.Payment;
import com.bookworm.bookstore.payment.domain.PaymentMethod;
import com.bookworm.bookstore.payment.domain.PaymentStatus;
import com.bookworm.bookstore.payment.dto.CardDetailsRequest;
import com.bookworm.bookstore.payment.dto.CompletePaymentRequest;
import com.bookworm.bookstore.payment.dto.PaymentResponse;
import com.bookworm.bookstore.payment.dto.RefundResponse;
import com.bookworm.bookstore.payment.repository.PaymentRepository;
import com.bookworm.bookstore.payment.repository.RefundRepository;
import com.bookworm.bookstore.wallet.service.WalletService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/** FR-60..62, BR-PAY-1..3: initiate → complete against the simulated gateway. Only masked card data is stored. */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final DateTimeFormatter EXPIRY = DateTimeFormatter.ofPattern("MM/yyyy");

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final OrderRepository orderRepository;
    private final SimulatedPaymentGateway gateway;
    private final WalletService walletService;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public PaymentService(PaymentRepository paymentRepository, RefundRepository refundRepository,
                          OrderRepository orderRepository, SimulatedPaymentGateway gateway,
                          WalletService walletService, ApplicationEventPublisher events, Clock clock) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.orderRepository = orderRepository;
        this.gateway = gateway;
        this.walletService = walletService;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public PaymentResponse initiate(Long userId, Long orderId, PaymentMethod method) {
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> NotFoundException.of("Order", orderId));
        requirePayable(order);
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setUserId(userId);
        payment.setMethod(method);
        payment.setStatus(PaymentStatus.INITIATED);
        payment.setAmount(MoneyUtil.scale(order.getTotalAmount()));
        payment.setCurrency(WalletService.CURRENCY);
        payment.setTransactionRef(ReferenceGenerator.transactionRef());
        payment.setInitiatedAt(Instant.now(clock));
        payment = paymentRepository.save(payment);
        log.info("payment id={} orderId={} method={} status=INITIATED", payment.getId(), orderId, method);
        return PaymentResponse.from(payment, List.of());
    }

    @Transactional
    public PaymentResponse complete(Long userId, Long paymentId, CompletePaymentRequest request) {
        CompletePaymentRequest req = request == null ? CompletePaymentRequest.empty() : request;
        Payment payment = paymentRepository.findByIdAndUserId(paymentId, userId)
                .orElseThrow(() -> NotFoundException.of("Payment", paymentId));
        if (payment.getStatus() != PaymentStatus.INITIATED) {
            throw new ConflictException(ErrorCode.PAYMENT_ALREADY_COMPLETED,
                    "Payment " + paymentId + " is already " + payment.getStatus());
        }
        Order order = payment.getOrder();
        requirePayable(order);
        // The order total can change between initiate and complete (FR-54 address change re-prices delivery while
        // PENDING_PAYMENT). Nothing has been charged yet, so charge the current total, never a stale snapshot.
        BigDecimal payable = MoneyUtil.scale(order.getTotalAmount());
        if (payment.getAmount() == null || payment.getAmount().compareTo(payable) != 0) {
            log.info("payment id={} amount re-synced {} -> {} (order total changed)", payment.getId(),
                    payment.getAmount(), payable);
            payment.setAmount(payable);
        }

        GatewayResult result = switch (payment.getMethod()) {
            case CREDIT_CARD, DEBIT_CARD -> payByCard(payment, req.card());
            case UPI -> payByUpi(payment, req.upiId());
            case WALLET -> walletService.debitForPayment(userId, payment.getAmount(), order.getOrderNumber())
                    ? GatewayResult.approved()
                    : GatewayResult.declined(SimulatedPaymentGateway.WALLET_INSUFFICIENT);
        };

        payment.setCompletedAt(Instant.now(clock));
        if (result.success()) {
            payment.setStatus(PaymentStatus.SUCCESS);
            payment.setFailureReason(null);
        } else {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason(result.failureReason());
        }
        payment = paymentRepository.saveAndFlush(payment);
        log.info("payment id={} orderId={} status={}", payment.getId(), order.getId(), payment.getStatus());
        if (result.success()) {
            events.publishEvent(new PaymentSucceededEvent(payment.getId(), order.getId(), userId,
                    payment.getAmount()));
        }
        return PaymentResponse.from(payment, List.of());
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(Long userId, Long paymentId) {
        Payment payment = paymentRepository.findByIdAndUserId(paymentId, userId)
                .orElseThrow(() -> NotFoundException.of("Payment", paymentId));
        return toResponse(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> listForOrder(Long userId, Long orderId) {
        orderRepository.findByIdAndUserId(orderId, userId).orElseThrow(() -> NotFoundException.of("Order", orderId));
        return paymentRepository.findByOrderIdOrderByInitiatedAtDescIdDesc(orderId).stream()
                .map(this::toResponse)
                .toList();
    }

    /** PENDING_PAYMENT and not already paid by another successful payment, else 422 INVALID_ORDER_STATE. */
    private void requirePayable(Order order) {
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new BusinessRuleException(ErrorCode.INVALID_ORDER_STATE,
                    "Order " + order.getOrderNumber() + " is " + order.getStatus() + " and cannot be paid");
        }
        if (paymentRepository.findFirstByOrderIdAndStatusOrderByCompletedAtDesc(order.getId(), PaymentStatus.SUCCESS)
                .isPresent()) {
            throw new BusinessRuleException(ErrorCode.INVALID_ORDER_STATE,
                    "Order " + order.getOrderNumber() + " is already paid");
        }
    }

    private PaymentResponse toResponse(Payment payment) {
        List<RefundResponse> refunds = refundRepository.findByPaymentIdOrderByCreatedAtAsc(payment.getId()).stream()
                .map(RefundResponse::from)
                .toList();
        return PaymentResponse.from(payment, refunds);
    }

    private GatewayResult payByCard(Payment payment, CardDetailsRequest card) {
        if (card == null) {
            throw new BusinessRuleException(ErrorCode.PAYMENT_METHOD_DETAILS_REQUIRED,
                    "Card details are required for " + payment.getMethod());
        }
        validateCard(card);
        String number = MaskingUtil.digitsOnly(card.cardNumber());
        payment.setCardNetwork(MaskingUtil.cardNetwork(number));
        payment.setCardLast4(MaskingUtil.last4(number));
        payment.setMaskedCard(MaskingUtil.maskCard(number));
        payment.setCardHolderName(card.nameOnCard().trim());
        return gateway.chargeCard(number);
    }

    private GatewayResult payByUpi(Payment payment, String upiId) {
        if (upiId == null || upiId.isBlank()) {
            throw new BusinessRuleException(ErrorCode.PAYMENT_METHOD_DETAILS_REQUIRED,
                    "A UPI id is required for UPI payments");
        }
        payment.setUpiIdMasked(MaskingUtil.maskUpi(upiId.trim()));
        return gateway.chargeUpi(upiId);
    }

    /** Luhn and expiry (not before the current month, from the clock) → 400 with field errors. */
    void validateCard(CardDetailsRequest card) {
        List<FieldErrorResponse> errors = new ArrayList<>();
        if (!MaskingUtil.luhnValid(card.cardNumber())) {
            errors.add(new FieldErrorResponse("card.cardNumber", "is not a valid card number"));
        }
        try {
            YearMonth expiry = YearMonth.parse(card.expiry(), EXPIRY);
            if (expiry.isBefore(YearMonth.now(clock))) {
                errors.add(new FieldErrorResponse("card.expiry", "card has expired"));
            }
        } catch (DateTimeParseException | NullPointerException e) {
            errors.add(new FieldErrorResponse("card.expiry", "must be MM/YYYY"));
        }
        if (!errors.isEmpty()) {
            throw new RequestValidationException(errors);
        }
    }
}
