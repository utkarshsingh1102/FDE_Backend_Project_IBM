package com.bookworm.bookstore.cart.web;

import com.bookworm.bookstore.cart.dto.BuyAgainResponse;
import com.bookworm.bookstore.cart.service.CartService;
import com.bookworm.bookstore.security.CurrentUser;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** FR-40 "Buy It Again". */
@RestController
public class BuyAgainController {

    private final CartService cartService;
    private final CurrentUser currentUser;

    public BuyAgainController(CartService cartService, CurrentUser currentUser) {
        this.cartService = cartService;
        this.currentUser = currentUser;
    }

    @PostMapping("/api/v1/orders/{orderId}/buy-again")
    public BuyAgainResponse buyAgain(@PathVariable Long orderId) {
        return cartService.buyAgain(currentUser.requireUserId(), orderId);
    }
}
