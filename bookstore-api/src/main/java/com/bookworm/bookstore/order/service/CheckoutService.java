package com.bookworm.bookstore.order.service;

import com.bookworm.bookstore.cart.domain.Cart;
import com.bookworm.bookstore.cart.domain.CartItem;
import com.bookworm.bookstore.cart.repository.CartRepository;
import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.dto.PriceSummaryResponse;
import com.bookworm.bookstore.common.events.OrderPlacedEvent;
import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.pricing.CouponEvaluator;
import com.bookworm.bookstore.common.pricing.DeliveryEstimator;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.pricing.PriceBreakdown;
import com.bookworm.bookstore.common.pricing.PricingCalculator;
import com.bookworm.bookstore.common.pricing.PricingLine;
import com.bookworm.bookstore.common.pricing.StorePolicySnapshot;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.common.util.ReferenceGenerator;
import com.bookworm.bookstore.coupon.domain.Coupon;
import com.bookworm.bookstore.coupon.repository.CouponRedemptionRepository;
import com.bookworm.bookstore.coupon.repository.CouponRepository;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderItem;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.domain.OrderStatusHistory;
import com.bookworm.bookstore.order.domain.ShippingAddress;
import com.bookworm.bookstore.order.dto.CheckoutPreviewResponse;
import com.bookworm.bookstore.order.dto.CheckoutRequest;
import com.bookworm.bookstore.order.dto.OrderResponse;
import com.bookworm.bookstore.order.dto.ShippingAddressResponse;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import com.bookworm.bookstore.store.repository.StoreRepository;
import com.bookworm.bookstore.user.domain.Address;
import com.bookworm.bookstore.user.repository.AddressRepository;
import com.bookworm.bookstore.user.repository.UserRepository;
import com.bookworm.bookstore.wallet.domain.Wallet;
import com.bookworm.bookstore.wallet.repository.WalletRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** FR-50 checkout preview and FR-51 place order (03-implementation-plan WP6 algorithm). */
@Service
public class CheckoutService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);

    private final CartRepository cartRepository;
    private final AddressRepository addressRepository;
    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final BookRepository bookRepository;
    private final CouponRepository couponRepository;
    private final CouponRedemptionRepository redemptionRepository;
    private final WalletRepository walletRepository;
    private final OrderRepository orderRepository;
    private final BookAccessGuard bookAccessGuard;
    private final PolicyProvider policyProvider;
    private final PricingCalculator pricingCalculator;
    private final CouponEvaluator couponEvaluator;
    private final DeliveryEstimator deliveryEstimator;
    private final OrderMapper orderMapper;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public CheckoutService(CartRepository cartRepository, AddressRepository addressRepository,
                           UserRepository userRepository, StoreRepository storeRepository,
                           BookRepository bookRepository, CouponRepository couponRepository,
                           CouponRedemptionRepository redemptionRepository, WalletRepository walletRepository,
                           OrderRepository orderRepository, BookAccessGuard bookAccessGuard,
                           PolicyProvider policyProvider, PricingCalculator pricingCalculator,
                           CouponEvaluator couponEvaluator, DeliveryEstimator deliveryEstimator,
                           OrderMapper orderMapper, ApplicationEventPublisher events, Clock clock) {
        this.cartRepository = cartRepository;
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.bookRepository = bookRepository;
        this.couponRepository = couponRepository;
        this.redemptionRepository = redemptionRepository;
        this.walletRepository = walletRepository;
        this.orderRepository = orderRepository;
        this.bookAccessGuard = bookAccessGuard;
        this.policyProvider = policyProvider;
        this.pricingCalculator = pricingCalculator;
        this.couponEvaluator = couponEvaluator;
        this.deliveryEstimator = deliveryEstimator;
        this.orderMapper = orderMapper;
        this.events = events;
        this.clock = clock;
    }

    /** Steps 1–6 without side effects. */
    @Transactional(readOnly = true)
    public CheckoutPreviewResponse preview(Long userId, CheckoutRequest request) {
        Quote q = quote(userId, request);
        List<CheckoutPreviewResponse.Item> items = q.lines().stream().map(l -> new CheckoutPreviewResponse.Item(
                l.bookId(), l.title(), l.authorName(), l.coverUrl(), l.format(), l.unitPrice(), l.quantity(),
                l.lineTotal(), true, l.stock(), l.estimatedDeliveryDate())).toList();
        return new CheckoutPreviewResponse(items, PriceSummaryResponse.from(q.breakdown()),
                ShippingAddressResponse.from(q.address()), q.zone(), q.estimatedDeliveryDate(), q.availablePoints(),
                q.breakdown().maxRedeemablePoints());
    }

    /** Steps 1–9 in one transaction; listeners clear the cart, record the coupon and debit the points. */
    @Transactional
    public OrderResponse placeOrder(Long userId, CheckoutRequest request) {
        Quote q = quote(userId, request);
        PriceBreakdown b = q.breakdown();
        Instant now = Instant.now(clock);

        // 8. reserve stock (conditional update; also flushes and clears the persistence context)
        for (Line line : q.lines()) {
            if (bookRepository.decrementStock(line.bookId(), line.quantity()) == 0) {
                throw new BusinessRuleException(ErrorCode.OUT_OF_STOCK, line.title() + " is out of stock");
            }
        }

        // 7. build the order with snapshots
        Order order = new Order();
        order.setOrderNumber(uniqueOrderNumber());
        order.setUser(userRepository.getReferenceById(userId));
        order.setStore(storeRepository.getReferenceById(q.policy().storeId()));
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setItemCount(b.itemCount());
        order.setSubtotal(b.subtotal());
        if (q.couponId() != null) {
            order.setCoupon(couponRepository.getReferenceById(q.couponId()));
        }
        order.setCouponCode(b.couponCode());
        order.setCouponDiscount(b.couponDiscount());
        order.setPointsRedeemed(b.pointsRedeemed());
        order.setPointsDiscount(b.pointsDiscount());
        order.setTaxableAmount(b.taxableAmount());
        order.setTaxRatePercent(b.taxRatePercent());
        order.setTaxAmount(b.taxAmount());
        order.setDeliveryCharge(b.deliveryCharge());
        order.setTotalAmount(b.totalAmount());
        order.setPointsEarned(0);
        order.setShippingAddress(q.address());
        order.setShippingZone(q.zone());
        order.setEstimatedDeliveryDate(q.estimatedDeliveryDate());
        order.setPlacedAt(now);
        for (Line line : q.lines()) {
            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setBook(bookRepository.getReferenceById(line.bookId()));
            item.setTitle(line.title());
            item.setAuthorName(line.authorName());
            item.setFormat(line.format());
            item.setCoverUrl(line.coverUrl());
            item.setUnitPrice(line.unitPrice());
            item.setQuantity(line.quantity());
            item.setLineTotal(line.lineTotal());
            order.getItems().add(item);
        }
        OrderStatusHistory history = new OrderStatusHistory();
        history.setOrder(order);
        history.setFromStatus(null);
        history.setToStatus(OrderStatus.PENDING_PAYMENT);
        history.setNote("Order placed");
        history.setChangedByUserId(userId);
        history.setChangedAt(now);
        order.getStatusHistory().add(history);

        // 9. save and publish
        Order saved = orderRepository.saveAndFlush(order);
        log.info("order placed id={} number={} user={} total={}", saved.getId(), saved.getOrderNumber(), userId,
                saved.getTotalAmount());
        events.publishEvent(new OrderPlacedEvent(saved.getId(), userId, q.couponId(), b.couponDiscount(),
                b.pointsRedeemed()));
        Order reloaded = orderRepository.findById(saved.getId()).orElseThrow();
        return orderMapper.toResponse(reloaded);
    }

    // ------------------------------------------------------------------ steps 1–6

    private Quote quote(Long userId, CheckoutRequest request) {
        // 1. cart
        Cart cart = cartRepository.findByUserId(userId).orElse(null);
        if (cart == null || cart.getItems().isEmpty()) {
            throw new BusinessRuleException(ErrorCode.CART_EMPTY, "Your cart is empty");
        }
        // 2. address
        Address address = addressRepository.findByIdAndUserId(request.addressId(), userId)
                .orElseThrow(() -> NotFoundException.of("Address", request.addressId()));
        // 3. lines
        List<Line> lines = new ArrayList<>();
        for (CartItem item : cart.getItems()) {
            Book book = item.getBook();
            if (!bookAccessGuard.isVisible(book)) {
                throw new BusinessRuleException(ErrorCode.OUT_OF_STOCK, book.getTitle() + " is no longer available");
            }
            if (item.getQuantity() > book.getStockQuantity()) {
                throw new BusinessRuleException(ErrorCode.OUT_OF_STOCK, "Only " + Math.max(0, book.getStockQuantity())
                        + " copies of " + book.getTitle() + " are in stock");
            }
            BigDecimal unitPrice = MoneyUtil.scale(book.getPrice());
            lines.add(new Line(book.getId(), book.getTitle(), book.getAuthor().getName(), book.getFormat(),
                    book.getCoverFrontUrl(), unitPrice, item.getQuantity(),
                    MoneyUtil.scale(unitPrice.multiply(BigDecimal.valueOf(item.getQuantity()))),
                    book.getDeliveryDays(), book.getStockQuantity(), deliveryEstimator.estimateForBook(book)));
        }
        // 4. policy, zone, ETA
        StorePolicySnapshot policy = policyProvider.current();
        boolean allDigital = lines.stream().allMatch(l -> l.format() == BookFormat.EBOOK);
        ShippingZone zone = deliveryEstimator.resolveZone(address.getPincode(), policy.warehousePincode(), allDigital);
        int maxDays = lines.stream().filter(l -> l.format() != BookFormat.EBOOK)
                .mapToInt(Line::deliveryDays).max().orElse(0);
        LocalDate eta = deliveryEstimator.estimate(maxDays, zone);
        List<PricingLine> pricingLines = lines.stream()
                .map(l -> new PricingLine(l.unitPrice(), l.quantity(), l.format(), l.deliveryDays())).toList();
        BigDecimal subtotal = MoneyUtil.scale(lines.stream().map(Line::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        // 5. coupon
        Long couponId = null;
        String couponCode = null;
        BigDecimal couponDiscount = MoneyUtil.ZERO;
        String code = request.couponCode() == null ? "" : request.couponCode().trim().toUpperCase(Locale.ROOT);
        if (!code.isEmpty()) {
            Coupon coupon = couponRepository.findByCodeIgnoreCase(code)
                    .orElseThrow(() -> new BusinessRuleException(ErrorCode.COUPON_INVALID, "Coupon code is invalid"));
            long used = redemptionRepository.countByCouponIdAndUserId(coupon.getId(), userId);
            couponDiscount = couponEvaluator.requireDiscount(coupon, subtotal, used, Instant.now(clock));
            couponId = coupon.getId();
            couponCode = coupon.getCode();
        }
        // 6. points
        int availablePoints = walletRepository.findByUserId(userId).map(Wallet::getGiftPoints).orElse(0);
        PriceBreakdown breakdown = pricingCalculator.calculate(pricingLines, couponCode, couponDiscount,
                request.redeemPointsOrZero(), availablePoints, zone, policy);
        return new Quote(lines, ShippingAddress.from(address), zone, eta, policy, couponId, availablePoints,
                breakdown);
    }

    private String uniqueOrderNumber() {
        LocalDate today = LocalDate.now(clock);
        String number;
        do {
            number = ReferenceGenerator.orderNumber(today);
        } while (orderRepository.existsByOrderNumber(number));
        return number;
    }

    /** Snapshot of one cart line, taken while the entities are managed. */
    private record Line(Long bookId, String title, String authorName, BookFormat format, String coverUrl,
                        BigDecimal unitPrice, int quantity, BigDecimal lineTotal, int deliveryDays, int stock,
                        LocalDate estimatedDeliveryDate) {
    }

    private record Quote(List<Line> lines, ShippingAddress address, ShippingZone zone, LocalDate estimatedDeliveryDate,
                         StorePolicySnapshot policy, Long couponId, int availablePoints, PriceBreakdown breakdown) {
    }
}
