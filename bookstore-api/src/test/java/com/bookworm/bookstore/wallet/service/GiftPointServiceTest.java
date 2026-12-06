package com.bookworm.bookstore.wallet.service;

import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.support.TestPolicies;
import com.bookworm.bookstore.wallet.domain.GiftPointTransaction;
import com.bookworm.bookstore.wallet.domain.PointTxnType;
import com.bookworm.bookstore.wallet.domain.Wallet;
import com.bookworm.bookstore.wallet.repository.GiftPointTransactionRepository;
import com.bookworm.bookstore.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** UT-WAL-01 (BR-PRC-8, BR-PRC-9, BR-ORD-6). */
class GiftPointServiceTest {

    private static final Long USER = 5L;

    private final WalletService walletService = mock(WalletService.class);
    private final WalletRepository walletRepository = mock(WalletRepository.class);
    private final GiftPointTransactionRepository txRepo = mock(GiftPointTransactionRepository.class);
    private final PolicyProvider policyProvider = mock(PolicyProvider.class);
    private final GiftPointService service = new GiftPointService(walletService, walletRepository, txRepo,
            policyProvider);

    private Wallet wallet;

    @BeforeEach
    void setUp() {
        wallet = new Wallet();
        wallet.setUserId(USER);
        when(walletService.getOrCreate(USER)).thenReturn(wallet);
        when(walletRepository.saveAndFlush(any(Wallet.class))).thenAnswer(inv -> inv.getArgument(0));
        when(policyProvider.current()).thenReturn(TestPolicies.defaultPolicy());
    }

    private GiftPointTransaction lastTxn() {
        ArgumentCaptor<GiftPointTransaction> captor = ArgumentCaptor.forClass(GiftPointTransaction.class);
        verify(txRepo, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void redeemDebitsAndRecordsBalanceAfter() {
        wallet.setGiftPoints(200);
        service.redeem(USER, 12L, 50, "BW-1");
        assertThat(wallet.getGiftPoints()).isEqualTo(150);
        GiftPointTransaction txn = lastTxn();
        assertThat(txn.getType()).isEqualTo(PointTxnType.REDEEM);
        assertThat(txn.getPoints()).isEqualTo(-50);
        assertThat(txn.getBalanceAfter()).isEqualTo(150);
        assertThat(txn.getOrderId()).isEqualTo(12L);
    }

    @Test
    void redeemMoreThanBalanceThrowsPointsInsufficient() {
        wallet.setGiftPoints(10);
        assertThatThrownBy(() -> service.redeem(USER, 12L, 50, "BW-1"))
                .isInstanceOfSatisfying(BusinessRuleException.class, e ->
                        assertThat(e.getCode()).isEqualTo(ErrorCode.POINTS_INSUFFICIENT));
        assertThat(wallet.getGiftPoints()).isEqualTo(10);
        verify(txRepo, never()).save(any());
    }

    @Test
    void reversalClampsAtBalance() {
        wallet.setGiftPoints(3);
        int reversed = service.reverse(USER, 12L, 4, "BW-1");
        assertThat(reversed).isEqualTo(3);
        assertThat(wallet.getGiftPoints()).isZero();
        GiftPointTransaction txn = lastTxn();
        assertThat(txn.getType()).isEqualTo(PointTxnType.REVERSAL);
        assertThat(txn.getPoints()).isEqualTo(-3);
        assertThat(txn.getBalanceAfter()).isZero();
    }

    @Test
    void reversalWithZeroBalanceIsSkipped() {
        wallet.setGiftPoints(0);
        assertThat(service.reverse(USER, 12L, 4, "BW-1")).isZero();
        verify(txRepo, never()).save(any());
    }

    @Test
    void restoreCredits() {
        wallet.setGiftPoints(4);
        service.restore(USER, 12L, 50, "BW-1");
        assertThat(wallet.getGiftPoints()).isEqualTo(54);
        GiftPointTransaction txn = lastTxn();
        assertThat(txn.getType()).isEqualTo(PointTxnType.RESTORE);
        assertThat(txn.getPoints()).isEqualTo(50);
        assertThat(txn.getBalanceAfter()).isEqualTo(54);
    }

    @Test
    void earnCreditsAndZeroIsSkipped() {
        service.earn(USER, 12L, 0, "BW-1");
        verify(txRepo, never()).save(any());
        service.earn(USER, 12L, 4, "BW-1");
        assertThat(wallet.getGiftPoints()).isEqualTo(4);
        assertThat(lastTxn().getType()).isEqualTo(PointTxnType.EARN);
    }

    @Test
    void welcomeBonusCreatesWalletWithPolicyBonus() {
        when(walletService.find(USER)).thenReturn(Optional.empty());
        service.grantWelcomeBonus(USER);
        assertThat(wallet.getGiftPoints()).isEqualTo(50);
        GiftPointTransaction txn = lastTxn();
        assertThat(txn.getType()).isEqualTo(PointTxnType.WELCOME_BONUS);
        assertThat(txn.getPoints()).isEqualTo(50);
        assertThat(txn.getBalanceAfter()).isEqualTo(50);
        assertThat(txn.getOrderId()).isNull();
    }

    @Test
    void welcomeBonusIsIdempotentWhenWalletExists() {
        when(walletService.find(USER)).thenReturn(Optional.of(wallet));
        service.grantWelcomeBonus(USER);
        verify(txRepo, times(0)).save(any());
    }
}
