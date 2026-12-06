package com.bookworm.bookstore.common.pricing;

import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.coupon.domain.Coupon;
import com.bookworm.bookstore.coupon.domain.DiscountType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;

/** BR-PRC-2 coupon validity and discount. */
@Component
public class CouponEvaluator {

    /**
     * Never throws for business reasons. reasonCode ∈ COUPON_INVALID (unknown/inactive), COUPON_EXPIRED
     * (now outside [validFrom, validTo]), COUPON_MIN_ORDER_NOT_MET, COUPON_USAGE_EXCEEDED (total or per user).
     *
     * @param coupon          null = unknown code
     * @param userRedemptions redemptions of this coupon by the caller so far
     */
    public CouponEvaluation evaluate(Coupon coupon, BigDecimal subtotal, long userRedemptions, Instant now) {
        if (coupon == null || !coupon.isActive()) {
            return invalid(ErrorCode.COUPON_INVALID, "Coupon code is invalid");
        }
        if (now.isBefore(coupon.getValidFrom()) || now.isAfter(coupon.getValidTo())) {
            return invalid(ErrorCode.COUPON_EXPIRED, "Coupon " + coupon.getCode() + " is not valid at this time");
        }
        if (subtotal.compareTo(coupon.getMinOrderAmount()) < 0) {
            return invalid(ErrorCode.COUPON_MIN_ORDER_NOT_MET, "Coupon " + coupon.getCode()
                    + " requires a minimum order of ₹" + MoneyUtil.scale(coupon.getMinOrderAmount()).toPlainString());
        }
        if (coupon.getUsageLimit() != null && coupon.getUsedCount() >= coupon.getUsageLimit()) {
            return invalid(ErrorCode.COUPON_USAGE_EXCEEDED, "Coupon " + coupon.getCode() + " is no longer available");
        }
        if (coupon.getPerUserLimit() != null && userRedemptions >= coupon.getPerUserLimit()) {
            return invalid(ErrorCode.COUPON_USAGE_EXCEEDED,
                    "You have already used coupon " + coupon.getCode() + " the maximum number of times");
        }
        BigDecimal discount;
        if (coupon.getDiscountType() == DiscountType.PERCENT) {
            discount = MoneyUtil.percentOf(subtotal, coupon.getDiscountValue());
            if (coupon.getMaxDiscount() != null && discount.compareTo(coupon.getMaxDiscount()) > 0) {
                discount = coupon.getMaxDiscount();
            }
        } else {
            discount = coupon.getDiscountValue();
        }
        if (discount.compareTo(subtotal) > 0) {
            discount = subtotal;
        }
        return new CouponEvaluation(true, MoneyUtil.scale(discount), null, "Coupon applied");
    }

    /** Same as {@link #evaluate} but throws {@link BusinessRuleException}(reasonCode, message) when invalid. */
    public BigDecimal requireDiscount(Coupon coupon, BigDecimal subtotal, long userRedemptions, Instant now) {
        CouponEvaluation e = evaluate(coupon, subtotal, userRedemptions, now);
        if (!e.valid()) {
            throw new BusinessRuleException(ErrorCode.valueOf(e.reasonCode()), e.message());
        }
        return e.discount();
    }

    private static CouponEvaluation invalid(ErrorCode code, String message) {
        return new CouponEvaluation(false, MoneyUtil.ZERO, code.name(), message);
    }
}
