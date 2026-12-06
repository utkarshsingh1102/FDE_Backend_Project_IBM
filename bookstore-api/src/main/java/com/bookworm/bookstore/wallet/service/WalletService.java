package com.bookworm.bookstore.wallet.service;

import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.common.util.ReferenceGenerator;
import com.bookworm.bookstore.common.web.PageRequests;
import com.bookworm.bookstore.common.web.PageResponse;
import com.bookworm.bookstore.wallet.domain.Wallet;
import com.bookworm.bookstore.wallet.domain.WalletTransaction;
import com.bookworm.bookstore.wallet.domain.WalletTxnType;
import com.bookworm.bookstore.wallet.dto.PointTransactionResponse;
import com.bookworm.bookstore.wallet.dto.WalletResponse;
import com.bookworm.bookstore.wallet.dto.WalletTransactionResponse;
import com.bookworm.bookstore.wallet.repository.GiftPointTransactionRepository;
import com.bookworm.bookstore.wallet.repository.WalletRepository;
import com.bookworm.bookstore.wallet.repository.WalletTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;

/** Wallet money (FR-64): balance, top-up, payment debits and refund credits, each with a ledger row. */
@Service
public class WalletService {

    private static final Logger log = LoggerFactory.getLogger(WalletService.class);
    public static final String CURRENCY = "INR";

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final GiftPointTransactionRepository giftPointTransactionRepository;
    private final PolicyProvider policyProvider;

    public WalletService(WalletRepository walletRepository, WalletTransactionRepository walletTransactionRepository,
                         GiftPointTransactionRepository giftPointTransactionRepository,
                         PolicyProvider policyProvider) {
        this.walletRepository = walletRepository;
        this.walletTransactionRepository = walletTransactionRepository;
        this.giftPointTransactionRepository = giftPointTransactionRepository;
        this.policyProvider = policyProvider;
    }

    @Transactional
    public WalletResponse getWallet(Long userId) {
        return toResponse(getOrCreate(userId));
    }

    @Transactional
    public WalletResponse topUp(Long userId, BigDecimal amount) {
        Wallet wallet = getOrCreate(userId);
        BigDecimal value = MoneyUtil.scale(amount);
        record(wallet, WalletTxnType.TOP_UP, value, ReferenceGenerator.transactionRef(), "Wallet top-up");
        log.info("wallet top-up userId={} amount={}", userId, value);
        return toResponse(wallet);
    }

    @Transactional(readOnly = true)
    public PageResponse<WalletTransactionResponse> transactions(Long userId, Integer page, Integer size) {
        Pageable pageable = PageRequests.of(page, size);
        Page<WalletTransaction> result = walletRepository.findByUserId(userId)
                .map(w -> walletTransactionRepository.findByWalletIdOrderByCreatedAtDescIdDesc(w.getId(), pageable))
                .orElseGet(() -> Page.empty(pageable));
        return PageResponse.from(result, WalletTransactionResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<PointTransactionResponse> pointTransactions(Long userId, Integer page, Integer size) {
        Pageable pageable = PageRequests.of(page, size);
        return PageResponse.from(walletRepository.findByUserId(userId)
                .map(w -> giftPointTransactionRepository.findByWalletIdOrderByCreatedAtDescIdDesc(w.getId(), pageable))
                .orElseGet(() -> Page.empty(pageable)), PointTransactionResponse::from);
    }

    public Optional<Wallet> find(Long userId) {
        return walletRepository.findByUserId(userId);
    }

    /** The user's wallet; a zero wallet is created lazily (legacy users without a wallet). */
    @Transactional
    public Wallet getOrCreate(Long userId) {
        return walletRepository.findByUserId(userId).orElseGet(() -> {
            Wallet wallet = new Wallet();
            wallet.setUserId(userId);
            wallet.setBalance(MoneyUtil.ZERO);
            wallet.setGiftPoints(0);
            return walletRepository.save(wallet);
        });
    }

    /** Debits {@code amount} for a WALLET payment. @return false (nothing written) when the balance is too low. */
    @Transactional
    public boolean debitForPayment(Long userId, BigDecimal amount, String reference) {
        Wallet wallet = getOrCreate(userId);
        BigDecimal value = MoneyUtil.scale(amount);
        if (wallet.getBalance().compareTo(value) < 0) {
            return false;
        }
        record(wallet, WalletTxnType.PAYMENT, value.negate(), reference, "Payment for order " + reference);
        return true;
    }

    /** Credits a refund to the wallet. */
    @Transactional
    public void creditRefund(Long userId, BigDecimal amount, String reference, String description) {
        record(getOrCreate(userId), WalletTxnType.REFUND, MoneyUtil.scale(amount), reference, description);
    }

    private void record(Wallet wallet, WalletTxnType type, BigDecimal signedAmount, String reference,
                        String description) {
        BigDecimal newBalance = MoneyUtil.scale(wallet.getBalance().add(signedAmount));
        wallet.setBalance(newBalance);
        walletRepository.saveAndFlush(wallet);
        WalletTransaction txn = new WalletTransaction();
        txn.setWallet(wallet);
        txn.setType(type);
        txn.setAmount(signedAmount);
        txn.setBalanceAfter(newBalance);
        txn.setReference(reference);
        txn.setDescription(description);
        walletTransactionRepository.save(txn);
    }

    private WalletResponse toResponse(Wallet wallet) {
        BigDecimal pointValue = MoneyUtil.scale(policyProvider.current().pointValue());
        BigDecimal pointsValue = MoneyUtil.scale(pointValue.multiply(BigDecimal.valueOf(wallet.getGiftPoints())));
        return new WalletResponse(MoneyUtil.scale(wallet.getBalance()), CURRENCY, wallet.getGiftPoints(), pointValue,
                pointsValue, wallet.getUpdatedAt());
    }
}
