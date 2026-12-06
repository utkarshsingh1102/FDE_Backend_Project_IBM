package com.bookworm.bookstore.wishlist.web;

import com.bookworm.bookstore.wishlist.dto.WishlistAddRequest;
import com.bookworm.bookstore.wishlist.dto.WishlistItemResponse;
import com.bookworm.bookstore.wishlist.service.WishlistService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/wishlist")
public class WishlistController {

    private final WishlistService wishlistService;

    public WishlistController(WishlistService wishlistService) {
        this.wishlistService = wishlistService;
    }

    @GetMapping
    public List<WishlistItemResponse> list() {
        return wishlistService.list();
    }

    @PostMapping
    public ResponseEntity<WishlistItemResponse> add(@Valid @RequestBody WishlistAddRequest request) {
        WishlistService.AddResult result = wishlistService.add(request.bookId());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.item());
    }

    @DeleteMapping("/{bookId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Long bookId) {
        wishlistService.remove(bookId);
    }
}
