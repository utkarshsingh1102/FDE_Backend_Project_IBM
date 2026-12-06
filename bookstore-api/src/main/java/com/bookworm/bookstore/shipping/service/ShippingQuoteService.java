package com.bookworm.bookstore.shipping.service;

import com.bookworm.bookstore.cart.domain.Cart;
import com.bookworm.bookstore.cart.domain.CartItem;
import com.bookworm.bookstore.cart.repository.CartRepository;
import com.bookworm.bookstore.catalog.domain.Book;
import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.common.access.BookAccessGuard;
import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.RequestValidationException;
import com.bookworm.bookstore.common.pricing.DeliveryEstimator;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.pricing.PricingCalculator;
import com.bookworm.bookstore.common.pricing.StorePolicySnapshot;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.security.CurrentUser;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import com.bookworm.bookstore.shipping.dto.ShippingQuoteRequest;
import com.bookworm.bookstore.shipping.dto.ShippingQuoteResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** FR-70: delivery charge and ETA for a PIN code (BR-SHP-1/2, BR-PRC-6). Read-only. */
@Service
public class ShippingQuoteService {

    public static final String CARRIER = "BookWorm Express";
    public static final String DIGITAL_CARRIER = "DIGITAL";

    private record Line(BigDecimal unitPrice, int quantity, BookFormat format, int deliveryDays) {
    }

    private final BookAccessGuard bookAccessGuard;
    private final CartRepository cartRepository;
    private final CurrentUser currentUser;
    private final PolicyProvider policyProvider;
    private final PricingCalculator pricingCalculator;
    private final DeliveryEstimator deliveryEstimator;
    private final Clock clock;

    public ShippingQuoteService(BookAccessGuard bookAccessGuard, CartRepository cartRepository,
                                CurrentUser currentUser, PolicyProvider policyProvider,
                                PricingCalculator pricingCalculator, DeliveryEstimator deliveryEstimator, Clock clock) {
        this.bookAccessGuard = bookAccessGuard;
        this.cartRepository = cartRepository;
        this.currentUser = currentUser;
        this.policyProvider = policyProvider;
        this.pricingCalculator = pricingCalculator;
        this.deliveryEstimator = deliveryEstimator;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ShippingQuoteResponse quote(ShippingQuoteRequest request) {
        List<Line> lines = new ArrayList<>();
        if (request.items() == null) {
            Long userId = currentUser.userId().orElseThrow(() -> RequestValidationException.of("items",
                    "must be provided when not authenticated"));
            Cart cart = cartRepository.findByUserId(userId).orElse(null);
            if (cart == null || cart.getItems().isEmpty()) {
                throw new BusinessRuleException(ErrorCode.CART_EMPTY, "Your cart is empty");
            }
            for (CartItem item : cart.getItems()) {
                lines.add(line(item.getBook(), item.getQuantity()));
            }
        } else {
            if (request.items().isEmpty()) {
                throw RequestValidationException.of("items", "must not be empty");
            }
            for (ShippingQuoteRequest.Item item : request.items()) {
                lines.add(line(bookAccessGuard.requireVisibleBook(item.bookId()), item.quantity()));
            }
        }
        return compute(request.pincode(), lines);
    }

    /** Product page: one copy of a visible book. */
    @Transactional(readOnly = true)
    public ShippingQuoteResponse estimate(Long bookId, String pincode) {
        return compute(pincode, List.of(line(bookAccessGuard.requireVisibleBook(bookId), 1)));
    }

    private static Line line(Book book, int quantity) {
        return new Line(book.getPrice(), quantity, book.getFormat(), book.getDeliveryDays());
    }

    private ShippingQuoteResponse compute(String pincode, List<Line> lines) {
        StorePolicySnapshot policy = policyProvider.current();
        BigDecimal subtotal = BigDecimal.ZERO;
        boolean hasPhysical = false;
        int maxDays = 0;
        for (Line l : lines) {
            subtotal = subtotal.add(l.unitPrice().multiply(BigDecimal.valueOf(l.quantity())));
            if (l.format() != BookFormat.EBOOK) {
                hasPhysical = true;
                maxDays = Math.max(maxDays, l.deliveryDays());
            }
        }
        subtotal = MoneyUtil.scale(subtotal);
        boolean allDigital = !hasPhysical;
        ShippingZone zone = deliveryEstimator.resolveZone(pincode, policy.warehousePincode(), allDigital);
        BigDecimal charge = pricingCalculator.deliveryCharge(subtotal, allDigital, zone, policy);
        boolean freeApplied = hasPhysical && subtotal.compareTo(policy.freeDeliveryThreshold()) >= 0;
        LocalDate eta = deliveryEstimator.estimate(maxDays, zone);
        int days = (int) ChronoUnit.DAYS.between(LocalDate.now(clock), eta);
        return new ShippingQuoteResponse(pincode, zone, subtotal, charge,
                MoneyUtil.scale(policy.freeDeliveryThreshold()), freeApplied, eta, days,
                allDigital ? DIGITAL_CARRIER : CARRIER);
    }
}
