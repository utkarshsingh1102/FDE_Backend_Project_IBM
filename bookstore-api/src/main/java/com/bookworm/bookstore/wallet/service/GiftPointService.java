package com.bookworm.bookstore.wallet.service;

import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.wallet.domain.GiftPointTransaction;
import com.bookworm.bookstore.wallet.domain.PointTxnType;
import com.bookworm.bookstore.wallet.domain.Wallet;
import com.bookworm.bookstore.wallet.repository.GiftPointTransactionRepository;
import com.bookworm.bookstore.wallet.repository.WalletRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Gift points ledger (FR-65, BR-PRC-8/9, BR-ORD-6). Every row records the running {@code balanceAfter}. */
@Service
public class GiftPointService {

    private static final Logger log = LoggerFactory.getLogger(GiftPointService.class);

    private final WalletService walletService;
    private final WalletRepository walletRepository;
    private final GiftPointTransactionRepository pointTransactionRepository;
    private final PolicyProvider policyProvider;

    public GiftPointService(WalletService walletService, WalletRepository walletRepository,
                            GiftPointTransactionRepository pointTransactionRepository,
                            PolicyProvider policyProvider) {
        this.walletService = walletService;
        this.walletRepository = walletRepository;
        this.pointTransactionRepository = pointTransactionRepository;
        this.policyProvider = policyProvider;
    }

    /** BR-PRC-9: creates the wallet (₹0.00) with the policy's welcome bonus. No-op when the wallet already exists. */
    @Transactional
    public void grantWelcomeBonus(Long userId) {
        if (walletService.find(userId).isPresent()) {
            log.warn("wallet already exists for userId={}, welcome bonus skipped", userId);
            return;
        }
        Wallet wallet = walletService.getOrCreate(userId);
        int bonus = policyProvider.current().welcomeBonusPoints();
        if (bonus > 0) {
            record(wallet, PointTxnType.WELCOME_BONUS, bonus, null, "Welcome bonus");
        }
    }

    /** Debit at order placement. @throws BusinessRuleException POINTS_INSUFFICIENT */
    @Transactional
    public void redeem(Long userId, Long orderId, int points, String orderNumber) {
        if (points <= 0) {
            return;
        }
        Wallet wallet = walletService.getOrCreate(userId);
        if (wallet.getGiftPoints() < points) {
            throw new BusinessRuleException(ErrorCode.POINTS_INSUFFICIENT,
                    "Insufficient gift points: available " + wallet.getGiftPoints() + ", requested " + points);
        }
        record(wallet, PointTxnType.REDEEM, -points, orderId, "Redeemed on order " + orderNumber);
    }

    /** Credit on CONFIRMED. */
    @Transactional
    public void earn(Long userId, Long orderId, int points, String orderNumber) {
        if (points <= 0) {
            return;
        }
        record(walletService.getOrCreate(userId), PointTxnType.EARN, points, orderId,
                "Earned on order " + orderNumber);
    }

    /** Give back redeemed points on cancel/return. */
    @Transactional
    public void restore(Long userId, Long orderId, int points, String orderNumber) {
        if (points <= 0) {
            return;
        }
        record(walletService.getOrCreate(userId), PointTxnType.RESTORE, points, orderId,
                "Restored from order " + orderNumber);
    }

    /** Take back earned points on cancel/return, clamped so the balance never goes negative; zero is skipped. */
    @Transactional
    public int reverse(Long userId, Long orderId, int points, String orderNumber) {
        if (points <= 0) {
            return 0;
        }
        Wallet wallet = walletService.getOrCreate(userId);
        int reversed = Math.min(points, Math.max(0, wallet.getGiftPoints()));
        if (reversed == 0) {
            return 0;
        }
        record(wallet, PointTxnType.REVERSAL, -reversed, orderId, "Reversed for order " + orderNumber);
        return reversed;
    }

    private void record(Wallet wallet, PointTxnType type, int signedPoints, Long orderId, String description) {
        int balance = wallet.getGiftPoints() + signedPoints;
        wallet.setGiftPoints(balance);
        walletRepository.saveAndFlush(wallet);
        GiftPointTransaction txn = new GiftPointTransaction();
        txn.setWallet(wallet);
        txn.setType(type);
        txn.setPoints(signedPoints);
        txn.setBalanceAfter(balance);
        txn.setOrderId(orderId);
        txn.setDescription(description);
        pointTransactionRepository.save(txn);
        log.info("gift points walletId={} type={} points={} balanceAfter={}", wallet.getId(), type, signedPoints,
                balance);
    }
}
