package com.bookworm.bookstore.wallet.web;

import com.bookworm.bookstore.common.web.PageResponse;
import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.wallet.dto.PointTransactionResponse;
import com.bookworm.bookstore.wallet.dto.TopUpRequest;
import com.bookworm.bookstore.wallet.dto.WalletResponse;
import com.bookworm.bookstore.wallet.dto.WalletTransactionResponse;
import com.bookworm.bookstore.wallet.service.WalletService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/wallet")
public class WalletController {

    private final WalletService walletService;
    private final CurrentUser currentUser;

    public WalletController(WalletService walletService, CurrentUser currentUser) {
        this.walletService = walletService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public WalletResponse getWallet() {
        return walletService.getWallet(currentUser.requireUserId());
    }

    @PostMapping("/top-up")
    public WalletResponse topUp(@Valid @RequestBody TopUpRequest request) {
        return walletService.topUp(currentUser.requireUserId(), request.amount());
    }

    @GetMapping("/transactions")
    public PageResponse<WalletTransactionResponse> transactions(@RequestParam(required = false) Integer page,
                                                                @RequestParam(required = false) Integer size) {
        return walletService.transactions(currentUser.requireUserId(), page, size);
    }

    @GetMapping("/points/transactions")
    public PageResponse<PointTransactionResponse> pointTransactions(@RequestParam(required = false) Integer page,
                                                                    @RequestParam(required = false) Integer size) {
        return walletService.pointTransactions(currentUser.requireUserId(), page, size);
    }
}
