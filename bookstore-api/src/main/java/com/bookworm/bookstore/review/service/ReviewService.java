package com.bookworm.bookstore.review.service;

import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.exception.ConflictException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.web.PageRequests;
import com.bookworm.bookstore.common.web.PageResponse;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.repository.OrderItemRepository;
import com.bookworm.bookstore.review.domain.Review;
import com.bookworm.bookstore.review.dto.ReviewRequest;
import com.bookworm.bookstore.review.dto.ReviewResponse;
import com.bookworm.bookstore.review.repository.ReviewRepository;
import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.user.domain.User;
import com.bookworm.bookstore.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.Set;

@Service
public class ReviewService {

    private static final Logger log = LoggerFactory.getLogger(ReviewService.class);

    /** CONFIRMED, SHIPPED, DELIVERED (FR-26): paid statuses except RETURNED / RETURN_REQUESTED are excluded as well. */
    private static final Set<OrderStatus> PURCHASED_STATUSES =
            EnumSet.of(OrderStatus.CONFIRMED, OrderStatus.SHIPPED, OrderStatus.DELIVERED);

    private final ReviewRepository reviewRepository;
    private final BookRepository bookRepository;
    private final UserRepository userRepository;
    private final OrderItemRepository orderItemRepository;
    private final BookAccessGuard bookAccessGuard;
    private final RatingCalculator ratingCalculator;
    private final CurrentUser currentUser;

    public ReviewService(ReviewRepository reviewRepository, BookRepository bookRepository,
                         UserRepository userRepository, OrderItemRepository orderItemRepository,
                         BookAccessGuard bookAccessGuard, RatingCalculator ratingCalculator,
                         CurrentUser currentUser) {
        this.reviewRepository = reviewRepository;
        this.bookRepository = bookRepository;
        this.userRepository = userRepository;
        this.orderItemRepository = orderItemRepository;
        this.bookAccessGuard = bookAccessGuard;
        this.ratingCalculator = ratingCalculator;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> list(Long bookId, Integer page, Integer size) {
        bookAccessGuard.requireVisibleBook(bookId);
        Long caller = currentUser.userId().orElse(null);
        return PageResponse.from(
                reviewRepository.findByBookIdOrderByCreatedAtDesc(bookId, PageRequests.of(page, size)),
                r -> ReviewResponse.from(r, caller));
    }

    @Transactional
    public ReviewResponse create(Long bookId, ReviewRequest request) {
        Long userId = currentUser.requireUserId();
        Book book = bookAccessGuard.requireVisibleBook(bookId);
        if (reviewRepository.existsByBookIdAndUserId(bookId, userId)) {
            throw new ConflictException(ErrorCode.DUPLICATE_REVIEW, "You have already reviewed this book");
        }
        User user = userRepository.findById(userId).orElseThrow(() -> NotFoundException.of("User", userId));
        Review review = new Review();
        review.setBook(book);
        review.setUser(user);
        review.setRating(request.rating());
        review.setText(request.comment());
        review.setVerifiedPurchase(orderItemRepository.hasPurchased(userId, bookId, PURCHASED_STATUSES));
        review = reviewRepository.saveAndFlush(review);
        ReviewResponse response = ReviewResponse.from(review, userId);

        RatingCalculator.Rating rating =
                ratingCalculator.onCreate(book.getRatingAverage(), book.getRatingCount(), request.rating());
        bookRepository.updateRating(bookId, rating.average(), rating.count());
        log.info("review created id={} bookId={} userId={}", response.id(), bookId, userId);
        return response;
    }

    @Transactional
    public ReviewResponse update(Long reviewId, ReviewRequest request) {
        Long userId = currentUser.requireUserId();
        Review review = reviewRepository.findByIdAndUserId(reviewId, userId)
                .orElseThrow(() -> NotFoundException.of("Review", reviewId));
        Book book = review.getBook();
        int oldRating = review.getRating();
        review.setRating(request.rating());
        review.setText(request.comment());
        review = reviewRepository.saveAndFlush(review);
        ReviewResponse response = ReviewResponse.from(review, userId);

        RatingCalculator.Rating rating = ratingCalculator.onUpdate(book.getRatingAverage(), book.getRatingCount(),
                oldRating, request.rating());
        bookRepository.updateRating(book.getId(), rating.average(), rating.count());
        log.info("review updated id={} bookId={}", reviewId, book.getId());
        return response;
    }

    @Transactional
    public void delete(Long reviewId) {
        Long userId = currentUser.requireUserId();
        Review review = (currentUser.isAdmin()
                ? reviewRepository.findById(reviewId)
                : reviewRepository.findByIdAndUserId(reviewId, userId))
                .orElseThrow(() -> NotFoundException.of("Review", reviewId));
        Book book = review.getBook();
        int oldRating = review.getRating();
        reviewRepository.delete(review);
        reviewRepository.flush();

        RatingCalculator.Rating rating =
                ratingCalculator.onDelete(book.getRatingAverage(), book.getRatingCount(), oldRating);
        bookRepository.updateRating(book.getId(), rating.average(), rating.count());
        log.info("review deleted id={} bookId={}", reviewId, book.getId());
    }
}
