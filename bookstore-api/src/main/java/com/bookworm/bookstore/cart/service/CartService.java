package com.bookworm.bookstore.cart.service;

import com.bookworm.bookstore.cart.domain.Cart;
import com.bookworm.bookstore.cart.domain.CartItem;
import com.bookworm.bookstore.cart.dto.BuyAgainResponse;
import com.bookworm.bookstore.cart.dto.CartCountResponse;
import com.bookworm.bookstore.cart.dto.CartItemResponse;
import com.bookworm.bookstore.cart.dto.CartResponse;
import com.bookworm.bookstore.cart.repository.CartRepository;
import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.dto.PriceSummaryResponse;
import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.pricing.DeliveryEstimator;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.pricing.PriceBreakdown;
import com.bookworm.bookstore.common.pricing.PricingCalculator;
import com.bookworm.bookstore.common.pricing.PricingLine;
import com.bookworm.bookstore.common.pricing.StorePolicySnapshot;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderItem;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import com.bookworm.bookstore.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Basket use cases (FR-35..40, BR-CRT-1). The cart is created lazily on the first write. */
@Service
public class CartService {

    private static final Logger log = LoggerFactory.getLogger(CartService.class);

    private final CartRepository cartRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final BookAccessGuard bookAccessGuard;
    private final PolicyProvider policyProvider;
    private final PricingCalculator pricingCalculator;
    private final DeliveryEstimator deliveryEstimator;
    private final Clock clock;

    public CartService(CartRepository cartRepository, UserRepository userRepository, OrderRepository orderRepository,
                       BookAccessGuard bookAccessGuard, PolicyProvider policyProvider,
                       PricingCalculator pricingCalculator, DeliveryEstimator deliveryEstimator, Clock clock) {
        this.cartRepository = cartRepository;
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.bookAccessGuard = bookAccessGuard;
        this.policyProvider = policyProvider;
        this.pricingCalculator = pricingCalculator;
        this.deliveryEstimator = deliveryEstimator;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CartResponse getCart(Long userId) {
        return toResponse(cartRepository.findByUserId(userId).orElse(null));
    }

    @Transactional(readOnly = true)
    public CartCountResponse count(Long userId) {
        int total = cartRepository.findByUserId(userId)
                .map(c -> c.getItems().stream().mapToInt(CartItem::getQuantity).sum())
                .orElse(0);
        return new CartCountResponse(total);
    }

    /** BR-CRT-1: adding an existing book increases its quantity; the resulting quantity is validated. */
    @Transactional
    public CartResponse addItem(Long userId, Long bookId, int quantity) {
        Book book = bookAccessGuard.requireVisibleBook(bookId);
        StorePolicySnapshot policy = policyProvider.current();
        Cart cart = getOrCreateCart(userId);
        Optional<CartItem> existing = findLine(cart, bookId);
        int newQuantity = existing.map(CartItem::getQuantity).orElse(0) + quantity;
        validateQuantity(book, newQuantity, policy);
        if (existing.isPresent()) {
            existing.get().setQuantity(newQuantity);
        } else {
            addLine(cart, book, newQuantity);
        }
        cartRepository.save(cart);
        return toResponse(cart);
    }

    @Transactional
    public CartResponse updateItem(Long userId, Long bookId, int quantity) {
        Cart cart = cartRepository.findByUserId(userId).orElseThrow(() -> notInCart(bookId));
        CartItem line = findLine(cart, bookId).orElseThrow(() -> notInCart(bookId));
        Book book = bookAccessGuard.requireVisibleBook(bookId);
        validateQuantity(book, quantity, policyProvider.current());
        line.setQuantity(quantity);
        cartRepository.save(cart);
        return toResponse(cart);
    }

    @Transactional
    public CartResponse removeItem(Long userId, Long bookId) {
        Cart cart = cartRepository.findByUserId(userId).orElseThrow(() -> notInCart(bookId));
        CartItem line = findLine(cart, bookId).orElseThrow(() -> notInCart(bookId));
        cart.getItems().remove(line);
        cartRepository.saveAndFlush(cart);
        return toResponse(cart);
    }

    @Transactional
    public void clear(Long userId) {
        cartRepository.findByUserId(userId).ifPresent(cart -> {
            cart.getItems().clear();
            cartRepository.saveAndFlush(cart);
        });
    }

    /**
     * FR-40 "Buy It Again": every item of an own order is added if still visible and in stock, its quantity capped
     * by the per-item limit, the eBook limit and the stock (taking quantities already in the cart into account).
     */
    @Transactional
    public BuyAgainResponse buyAgain(Long userId, Long orderId) {
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> NotFoundException.of("Order", orderId));
        StorePolicySnapshot policy = policyProvider.current();
        Cart cart = getOrCreateCart(userId);
        List<Long> added = new ArrayList<>();
        List<BuyAgainResponse.SkippedItem> skipped = new ArrayList<>();
        for (OrderItem item : order.getItems()) {
            Book book = item.getBook();
            Long bookId = book.getId();
            if (!bookAccessGuard.isVisible(book)) {
                skipped.add(new BuyAgainResponse.SkippedItem(bookId, "UNAVAILABLE"));
                continue;
            }
            if (book.getStockQuantity() <= 0) {
                skipped.add(new BuyAgainResponse.SkippedItem(bookId, ErrorCode.OUT_OF_STOCK.name()));
                continue;
            }
            Optional<CartItem> existing = findLine(cart, bookId);
            int inCart = existing.map(CartItem::getQuantity).orElse(0);
            int allowed = Math.min(maxQuantity(book, policy), book.getStockQuantity()) - inCart;
            int toAdd = Math.min(item.getQuantity(), allowed);
            if (toAdd <= 0) {
                skipped.add(new BuyAgainResponse.SkippedItem(bookId, ErrorCode.QUANTITY_LIMIT_EXCEEDED.name()));
                continue;
            }
            if (existing.isPresent()) {
                existing.get().setQuantity(inCart + toAdd);
            } else {
                addLine(cart, book, toAdd);
            }
            added.add(bookId);
        }
        cartRepository.save(cart);
        log.info("buy-again order id={} user={} added={} skipped={}", orderId, userId, added.size(), skipped.size());
        return new BuyAgainResponse(toResponse(cart), added, skipped);
    }

    // ------------------------------------------------------------------ helpers

    /** BR-CRT-1 checks in order: per-item limit, eBook limit (both QUANTITY_LIMIT_EXCEEDED), stock (OUT_OF_STOCK). */
    void validateQuantity(Book book, int quantity, StorePolicySnapshot policy) {
        if (quantity > policy.maxQtyPerItem()) {
            throw new BusinessRuleException(ErrorCode.QUANTITY_LIMIT_EXCEEDED,
                    "At most " + policy.maxQtyPerItem() + " copies of a book can be ordered");
        }
        if (book.getFormat() == BookFormat.EBOOK && quantity > 1) {
            throw new BusinessRuleException(ErrorCode.QUANTITY_LIMIT_EXCEEDED,
                    "eBooks can only be bought one copy at a time");
        }
        if (quantity > book.getStockQuantity()) {
            throw new BusinessRuleException(ErrorCode.OUT_OF_STOCK,
                    "Only " + Math.max(0, book.getStockQuantity()) + " copies of " + book.getTitle() + " are in stock");
        }
    }

    private static int maxQuantity(Book book, StorePolicySnapshot policy) {
        return book.getFormat() == BookFormat.EBOOK ? Math.min(1, policy.maxQtyPerItem()) : policy.maxQtyPerItem();
    }

    private Cart getOrCreateCart(Long userId) {
        return cartRepository.findByUserId(userId).orElseGet(() -> {
            Cart cart = new Cart();
            cart.setUser(userRepository.getReferenceById(userId));
            return cartRepository.save(cart);
        });
    }

    private void addLine(Cart cart, Book book, int quantity) {
        CartItem item = new CartItem();
        item.setCart(cart);
        item.setBook(book);
        item.setQuantity(quantity);
        item.setAddedAt(Instant.now(clock));
        cart.getItems().add(item);
    }

    private static Optional<CartItem> findLine(Cart cart, Long bookId) {
        return cart.getItems().stream().filter(i -> i.getBook().getId().equals(bookId)).findFirst();
    }

    private static NotFoundException notInCart(Long bookId) {
        return new NotFoundException("Book " + bookId + " is not in the cart");
    }

    /** Cart view: summary priced without coupon/points; delivery assumes REGIONAL (DIGITAL for eBook-only carts). */
    private CartResponse toResponse(Cart cart) {
        StorePolicySnapshot policy = policyProvider.current();
        List<CartItem> items = cart == null ? List.of() : cart.getItems();
        List<CartItemResponse> lines = new ArrayList<>(items.size());
        List<PricingLine> pricingLines = new ArrayList<>(items.size());
        int totalQuantity = 0;
        boolean allDigital = !items.isEmpty();
        for (CartItem item : items) {
            Book book = item.getBook();
            boolean visible = bookAccessGuard.isVisible(book);
            int available = visible ? Math.max(0, book.getStockQuantity()) : 0;
            BigDecimal unitPrice = MoneyUtil.scale(book.getPrice());
            lines.add(new CartItemResponse(book.getId(), book.getTitle(), book.getAuthor().getName(),
                    book.getCoverFrontUrl(), book.getFormat(), unitPrice, item.getQuantity(),
                    MoneyUtil.scale(unitPrice.multiply(BigDecimal.valueOf(item.getQuantity()))),
                    visible && available >= item.getQuantity(), available,
                    deliveryEstimator.estimateForBook(book)));
            pricingLines.add(new PricingLine(unitPrice, item.getQuantity(), book.getFormat(), book.getDeliveryDays()));
            totalQuantity += item.getQuantity();
            if (book.getFormat() != BookFormat.EBOOK) {
                allDigital = false;
            }
        }
        PriceBreakdown breakdown = pricingCalculator.calculate(pricingLines, null, null, 0, 0,
                allDigital ? ShippingZone.DIGITAL : ShippingZone.REGIONAL, policy);
        return new CartResponse(lines, totalQuantity, PriceSummaryResponse.from(breakdown),
                cart == null ? null : cart.getUpdatedAt());
    }
}
