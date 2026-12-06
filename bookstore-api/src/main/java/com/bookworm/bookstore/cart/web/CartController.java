package com.bookworm.bookstore.cart.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.bookworm.bookstore.cart.dto.AddCartItemRequest;
import com.bookworm.bookstore.cart.dto.CartCountResponse;
import com.bookworm.bookstore.cart.dto.CartResponse;
import com.bookworm.bookstore.cart.dto.UpdateCartItemRequest;
import com.bookworm.bookstore.cart.service.CartService;
import com.bookworm.bookstore.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** FR-35..39: the caller's basket. */
@RestController
@RequestMapping("/api/v1/cart")
public class CartController {

    private final CartService cartService;
    private final CurrentUser currentUser;

    public CartController(CartService cartService, CurrentUser currentUser) {
        this.cartService = cartService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public CartResponse getCart() {
        return cartService.getCart(currentUser.requireUserId());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> clearCart() {
        cartService.clear(currentUser.requireUserId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/count")
    public CartCountResponse count() {
        return cartService.count(currentUser.requireUserId());
    }

    @PostMapping("/items")
    public CartResponse addItem(@Valid @RequestBody AddCartItemRequest request) {
        return cartService.addItem(currentUser.requireUserId(), request.bookId(), request.quantityOrDefault());
    }

    @PutMapping("/items/{bookId}")
    public CartResponse updateItem(@PathVariable Long bookId, @Valid @RequestBody UpdateCartItemRequest request) {
        return cartService.updateItem(currentUser.requireUserId(), bookId, request.quantity());
    }

    @DeleteMapping("/items/{bookId}")
    public CartResponse removeItem(@PathVariable Long bookId) {
        return cartService.removeItem(currentUser.requireUserId(), bookId);
    }
}
