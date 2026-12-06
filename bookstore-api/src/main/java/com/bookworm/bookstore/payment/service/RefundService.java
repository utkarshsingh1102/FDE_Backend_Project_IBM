package com.bookworm.bookstore.payment.service;

import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.common.util.ReferenceGenerator;
import com.bookworm.bookstore.payment.domain.Payment;
import com.bookworm.bookstore.payment.domain.PaymentMethod;
import com.bookworm.bookstore.payment.domain.PaymentStatus;
import com.bookworm.bookstore.payment.domain.Refund;
import com.bookworm.bookstore.payment.domain.RefundDestination;
import com.bookworm.bookstore.payment.repository.PaymentRepository;
import com.bookworm.bookstore.payment.repository.RefundRepository;
import com.bookworm.bookstore.wallet.service.WalletService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** FR-63: full refund of the successful payment; WALLET payments back to the wallet, others to the original method. */
@Service
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final WalletService walletService;

    public RefundService(PaymentRepository paymentRepository, RefundRepository refundRepository,
                         WalletService walletService) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.walletService = walletService;
    }

    /** @return the refund, or empty when the order has no SUCCESS payment (nothing to refund) */
    @Transactional
    public Optional<Refund> refundOrder(Long orderId, String reason) {
        Optional<Payment> found = paymentRepository.findFirstByOrderIdAndStatusOrderByCompletedAtDesc(orderId,
                PaymentStatus.SUCCESS);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Payment payment = found.get();
        boolean toWallet = payment.getMethod() == PaymentMethod.WALLET;
        Refund refund = new Refund();
        refund.setPayment(payment);
        refund.setOrderId(orderId);
        refund.setAmount(MoneyUtil.scale(payment.getAmount()));
        refund.setDestination(toWallet ? RefundDestination.WALLET : RefundDestination.ORIGINAL_METHOD);
        refund.setRefundRef(ReferenceGenerator.refundRef());
        refund.setReason(reason);
        refund = refundRepository.save(refund);
        if (toWallet) {
            walletService.creditRefund(payment.getUserId(), refund.getAmount(), refund.getRefundRef(),
                    reason + " (" + payment.getOrder().getOrderNumber() + ")");
        }
        payment.setStatus(PaymentStatus.REFUNDED);
        paymentRepository.save(payment);
        log.info("payment id={} status=REFUNDED refundId={} destination={}", payment.getId(), refund.getId(),
                refund.getDestination());
        return Optional.of(refund);
    }
}
