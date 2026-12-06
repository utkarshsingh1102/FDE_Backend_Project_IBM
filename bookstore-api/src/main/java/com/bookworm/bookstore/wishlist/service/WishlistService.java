package com.bookworm.bookstore.wishlist.service;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.mapper.BookMapper;
import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.user.repository.UserRepository;
import com.bookworm.bookstore.wishlist.domain.WishlistItem;
import com.bookworm.bookstore.wishlist.dto.WishlistItemResponse;
import com.bookworm.bookstore.wishlist.repository.WishlistItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class WishlistService {

    private static final Logger log = LoggerFactory.getLogger(WishlistService.class);

    /** {@code created} is false when the book was already on the wishlist. */
    public record AddResult(WishlistItemResponse item, boolean created) {
    }

    private final WishlistItemRepository wishlistItemRepository;
    private final UserRepository userRepository;
    private final BookAccessGuard bookAccessGuard;
    private final BookMapper bookMapper;
    private final CurrentUser currentUser;

    public WishlistService(WishlistItemRepository wishlistItemRepository, UserRepository userRepository,
                           BookAccessGuard bookAccessGuard, BookMapper bookMapper, CurrentUser currentUser) {
        this.wishlistItemRepository = wishlistItemRepository;
        this.userRepository = userRepository;
        this.bookAccessGuard = bookAccessGuard;
        this.bookMapper = bookMapper;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public List<WishlistItemResponse> list() {
        return wishlistItemRepository.findByUserIdOrderByCreatedAtDesc(currentUser.requireUserId()).stream()
                .filter(i -> bookAccessGuard.isVisible(i.getBook()))
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AddResult add(Long bookId) {
        Long userId = currentUser.requireUserId();
        Book book = bookAccessGuard.requireVisibleBook(bookId);
        Optional<WishlistItem> existing = wishlistItemRepository.findByUserIdAndBookId(userId, bookId);
        if (existing.isPresent()) {
            return new AddResult(toResponse(existing.get()), false);
        }
        User user = userRepository.findById(userId).orElseThrow(() -> NotFoundException.of("User", userId));
        WishlistItem item = new WishlistItem();
        item.setUser(user);
        item.setBook(book);
        item = wishlistItemRepository.saveAndFlush(item);
        log.info("wishlist add userId={} bookId={}", userId, bookId);
        return new AddResult(toResponse(item), true);
    }

    @Transactional
    public void remove(Long bookId) {
        wishlistItemRepository.deleteByUserIdAndBookId(currentUser.requireUserId(), bookId);
    }

    private WishlistItemResponse toResponse(WishlistItem item) {
        Book book = item.getBook();
        return new WishlistItemResponse(book.getId(), bookMapper.toSummary(book), item.getCreatedAt());
    }
}
