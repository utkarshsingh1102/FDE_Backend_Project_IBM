package com.bookworm.bookstore.coupon.service;

import com.bookworm.bookstore.cart.domain.Cart;
import com.bookworm.bookstore.cart.domain.CartItem;
import com.bookworm.bookstore.cart.repository.CartRepository;
import com.bookworm.bookstore.common.dto.FieldErrorResponse;
import com.bookworm.bookstore.common.exception.ConflictException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.exception.RequestValidationException;
import com.bookworm.bookstore.common.pricing.CouponEvaluation;
import com.bookworm.bookstore.common.pricing.CouponEvaluator;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.coupon.domain.Coupon;
import com.bookworm.bookstore.coupon.domain.DiscountType;
import com.bookworm.bookstore.coupon.dto.CouponPublicResponse;
import com.bookworm.bookstore.coupon.dto.CouponRequest;
import com.bookworm.bookstore.coupon.dto.CouponResponse;
import com.bookworm.bookstore.coupon.dto.CouponValidationResponse;
import com.bookworm.bookstore.coupon.repository.CouponRedemptionRepository;
import com.bookworm.bookstore.coupon.repository.CouponRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Coupons: public list (FR-45), validation against the cart (FR-46) and admin CRUD (FR-85). */
@Service
public class CouponService {

    private static final Logger log = LoggerFactory.getLogger(CouponService.class);
    private static final BigDecimal MAX_PERCENT = new BigDecimal("100");

    private final CouponRepository couponRepository;
    private final CouponRedemptionRepository redemptionRepository;
    private final CartRepository cartRepository;
    private final CouponEvaluator couponEvaluator;
    private final Clock clock;

    public CouponService(CouponRepository couponRepository, CouponRedemptionRepository redemptionRepository,
                         CartRepository cartRepository, CouponEvaluator couponEvaluator, Clock clock) {
        this.couponRepository = couponRepository;
        this.redemptionRepository = redemptionRepository;
        this.cartRepository = cartRepository;
        this.couponEvaluator = couponEvaluator;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CouponPublicResponse> listAvailable() {
        return couponRepository.findAvailable(Instant.now(clock)).stream().map(CouponPublicResponse::from).toList();
    }

    /** Validates {@code code} against the caller's current cart subtotal; never fails for business reasons. */
    @Transactional(readOnly = true)
    public CouponValidationResponse validate(Long userId, String rawCode) {
        String code = normalize(rawCode);
        Cart cart = cartRepository.findByUserId(userId).orElse(null);
        if (cart == null || cart.getItems().isEmpty()) {
            return new CouponValidationResponse(code, false, MoneyUtil.ZERO, MoneyUtil.ZERO,
                    "Your cart is empty", ErrorCode.CART_EMPTY.name());
        }
        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartItem item : cart.getItems()) {
            subtotal = subtotal.add(item.getBook().getPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        subtotal = MoneyUtil.scale(subtotal);
        Coupon coupon = couponRepository.findByCodeIgnoreCase(code).orElse(null);
        long userRedemptions = coupon == null ? 0 : redemptionRepository.countByCouponIdAndUserId(coupon.getId(), userId);
        CouponEvaluation evaluation = couponEvaluator.evaluate(coupon, subtotal, userRedemptions, Instant.now(clock));
        String responseCode = coupon == null ? code : coupon.getCode();
        if (evaluation.valid()) {
            return new CouponValidationResponse(responseCode, true, evaluation.discount(), subtotal,
                    "Coupon applied - you save Rs " + evaluation.discount().toPlainString(), null);
        }
        String message = evaluation.message();
        if (ErrorCode.COUPON_MIN_ORDER_NOT_MET.name().equals(evaluation.reasonCode())) {
            BigDecimal missing = MoneyUtil.scale(coupon.getMinOrderAmount().subtract(subtotal));
            message = "Add items worth Rs " + missing.toPlainString() + " more to use this coupon";
        }
        return new CouponValidationResponse(responseCode, false, MoneyUtil.ZERO, subtotal, message,
                evaluation.reasonCode());
    }

    // ------------------------------------------------------------------ admin

    @Transactional(readOnly = true)
    public List<CouponResponse> adminList() {
        return couponRepository.findAll(Sort.by("id")).stream().map(CouponResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public CouponResponse adminGet(Long couponId) {
        return CouponResponse.from(require(couponId));
    }

    @Transactional
    public CouponResponse create(CouponRequest request) {
        validateRules(request);
        String code = normalize(request.code());
        if (couponRepository.existsByCodeIgnoreCase(code)) {
            throw duplicate(code);
        }
        Coupon coupon = new Coupon();
        apply(coupon, request, code);
        coupon.setUsedCount(0);
        Coupon saved = couponRepository.save(coupon);
        log.info("coupon created id={} code={}", saved.getId(), code);
        return CouponResponse.from(saved);
    }

    @Transactional
    public CouponResponse update(Long couponId, CouponRequest request) {
        Coupon coupon = require(couponId);
        validateRules(request);
        String code = normalize(request.code());
        couponRepository.findByCodeIgnoreCase(code)
                .filter(other -> !other.getId().equals(coupon.getId()))
                .ifPresent(other -> {
                    throw duplicate(code);
                });
        apply(coupon, request, code);
        log.info("coupon updated id={} code={}", couponId, code);
        return CouponResponse.from(couponRepository.save(coupon));
    }

    /** Soft delete: {@code active = false}. */
    @Transactional
    public void deactivate(Long couponId) {
        Coupon coupon = require(couponId);
        coupon.setActive(false);
        couponRepository.save(coupon);
        log.info("coupon deactivated id={} code={}", couponId, coupon.getCode());
    }

    private Coupon require(Long couponId) {
        return couponRepository.findById(couponId).orElseThrow(() -> NotFoundException.of("Coupon", couponId));
    }

    private static void apply(Coupon coupon, CouponRequest r, String code) {
        coupon.setCode(code);
        coupon.setDescription(r.description().trim());
        coupon.setDiscountType(r.discountType());
        coupon.setDiscountValue(MoneyUtil.scale(r.discountValue()));
        coupon.setMaxDiscount(r.maxDiscount() == null ? null : MoneyUtil.scale(r.maxDiscount()));
        coupon.setMinOrderAmount(MoneyUtil.scale(r.minOrderAmount() == null ? BigDecimal.ZERO : r.minOrderAmount()));
        coupon.setValidFrom(r.validFrom());
        coupon.setValidTo(r.validTo());
        coupon.setUsageLimit(r.usageLimit());
        coupon.setPerUserLimit(r.perUserLimit());
        coupon.setActive(r.active() == null || r.active());
    }

    private static void validateRules(CouponRequest r) {
        List<FieldErrorResponse> errors = new ArrayList<>();
        if (!r.validTo().isAfter(r.validFrom())) {
            errors.add(new FieldErrorResponse("validTo", "must be after validFrom"));
        }
        if (r.discountType() == DiscountType.PERCENT && r.discountValue().compareTo(MAX_PERCENT) > 0) {
            errors.add(new FieldErrorResponse("discountValue", "must be at most 100 for PERCENT coupons"));
        }
        if (!errors.isEmpty()) {
            throw new RequestValidationException(errors);
        }
    }

    private static ConflictException duplicate(String code) {
        return new ConflictException(ErrorCode.COUPON_CODE_EXISTS, "Coupon code " + code + " already exists");
    }

    private static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }
}
