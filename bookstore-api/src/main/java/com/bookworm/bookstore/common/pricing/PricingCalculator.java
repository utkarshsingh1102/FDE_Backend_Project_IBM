package com.bookworm.bookstore.common.pricing;

import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** BR-PRC-1..8 (01-requirements-analysis §5). Pure: no repositories, no clock. */
@Component
public class PricingCalculator {

    /**
     * @param couponDiscount already evaluated discount (see {@link CouponEvaluator}); null = 0; capped at subtotal
     * @param redeemPoints   points the customer wants to use (≤ 0 = none)
     * @param zone           null = REGIONAL (cart view without address)
     * @throws BusinessRuleException POINTS_REDEEM_LIMIT_EXCEEDED when redeemPoints exceeds the policy limit,
     *                               POINTS_INSUFFICIENT when it exceeds availablePoints
     */
    public PriceBreakdown calculate(List<PricingLine> lines, String couponCode, BigDecimal couponDiscount,
                                    int redeemPoints, int availablePoints, ShippingZone zone,
                                    StorePolicySnapshot policy) {
        int itemCount = 0;
        BigDecimal subtotal = BigDecimal.ZERO;
        boolean hasPhysical = false;
        for (PricingLine line : lines) {
            itemCount += line.quantity();
            subtotal = subtotal.add(line.unitPrice().multiply(BigDecimal.valueOf(line.quantity())));
            if (line.format() != BookFormat.EBOOK) {
                hasPhysical = true;
            }
        }
        subtotal = MoneyUtil.scale(subtotal);
        boolean allDigital = !lines.isEmpty() && !hasPhysical;

        BigDecimal coupon = MoneyUtil.scale(couponDiscount == null ? BigDecimal.ZERO : couponDiscount);
        if (coupon.compareTo(subtotal) > 0) {
            coupon = subtotal;
        }
        if (coupon.signum() < 0) {
            coupon = MoneyUtil.ZERO;
        }

        int policyMax = maxRedeemablePoints(subtotal, coupon, policy);
        int points = Math.max(0, redeemPoints);
        if (points > policyMax) {
            throw new BusinessRuleException(ErrorCode.POINTS_REDEEM_LIMIT_EXCEEDED,
                    "At most " + policyMax + " gift points can be redeemed on this order");
        }
        if (points > availablePoints) {
            throw new BusinessRuleException(ErrorCode.POINTS_INSUFFICIENT,
                    "Insufficient gift points: available " + Math.max(0, availablePoints) + ", requested " + points);
        }
        BigDecimal pointsDiscount = MoneyUtil.scale(policy.pointValue().multiply(BigDecimal.valueOf(points)));

        BigDecimal taxable = subtotal.subtract(coupon).subtract(pointsDiscount);
        if (taxable.signum() < 0) {
            taxable = MoneyUtil.ZERO;
        }
        taxable = MoneyUtil.scale(taxable);
        BigDecimal tax = MoneyUtil.percentOf(taxable, policy.taxRatePercent());

        BigDecimal delivery = lines.isEmpty() ? MoneyUtil.ZERO : deliveryCharge(subtotal, allDigital, zone, policy);
        boolean freeDeliveryApplied = hasPhysical && subtotal.compareTo(policy.freeDeliveryThreshold()) >= 0;
        BigDecimal amountToFree = hasPhysical && !freeDeliveryApplied
                ? MoneyUtil.scale(policy.freeDeliveryThreshold().subtract(subtotal))
                : MoneyUtil.ZERO;

        BigDecimal total = MoneyUtil.scale(taxable.add(tax).add(delivery));
        return new PriceBreakdown(itemCount, subtotal, couponCode, coupon, points, pointsDiscount, taxable,
                MoneyUtil.scale(policy.taxRatePercent()), tax, delivery, freeDeliveryApplied, amountToFree, total,
                pointsToEarn(total, policy), Math.max(0, Math.min(policyMax, availablePoints)));
    }

    /** BR-PRC-3: floor((subtotal − couponDiscount) × maxPointsRedeemPercent / 100 / pointValue). */
    public int maxRedeemablePoints(BigDecimal subtotal, BigDecimal couponDiscount, StorePolicySnapshot policy) {
        BigDecimal base = subtotal.subtract(couponDiscount == null ? BigDecimal.ZERO : couponDiscount);
        if (base.signum() <= 0 || policy.pointValue().signum() <= 0) {
            return 0;
        }
        BigDecimal rupees = base.multiply(BigDecimal.valueOf(policy.maxPointsRedeemPercent()))
                .divide(MoneyUtil.HUNDRED, 10, RoundingMode.DOWN);
        return rupees.divide(policy.pointValue(), 0, RoundingMode.DOWN).intValueExact();
    }

    /** BR-PRC-6: 0 for eBook-only; 0 when subtotal ≥ threshold; else zone charge (null zone = REGIONAL). */
    public BigDecimal deliveryCharge(BigDecimal subtotal, boolean allDigital, ShippingZone zone,
                                     StorePolicySnapshot policy) {
        if (allDigital || zone == ShippingZone.DIGITAL) {
            return MoneyUtil.ZERO;
        }
        if (subtotal.compareTo(policy.freeDeliveryThreshold()) >= 0) {
            return MoneyUtil.ZERO;
        }
        ShippingZone z = zone == null ? ShippingZone.REGIONAL : zone;
        BigDecimal charge = switch (z) {
            case LOCAL -> policy.localDeliveryCharge();
            case NATIONAL -> policy.nationalDeliveryCharge();
            default -> policy.regionalDeliveryCharge();
        };
        return MoneyUtil.scale(charge);
    }

    /** BR-PRC-8: floor(total / 100) × pointsEarnPer100. */
    public int pointsToEarn(BigDecimal totalAmount, StorePolicySnapshot policy) {
        if (totalAmount == null || totalAmount.signum() <= 0) {
            return 0;
        }
        int hundreds = totalAmount.divide(MoneyUtil.HUNDRED, 0, RoundingMode.DOWN).intValueExact();
        return hundreds * policy.pointsEarnPer100();
    }
}
