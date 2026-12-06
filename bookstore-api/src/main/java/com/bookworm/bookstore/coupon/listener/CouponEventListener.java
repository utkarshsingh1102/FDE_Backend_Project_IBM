package com.bookworm.bookstore.coupon.listener;

import com.bookworm.bookstore.common.events.OrderPlacedEvent;
import com.bookworm.bookstore.common.events.OrderStatusChangedEvent;
import com.bookworm.bookstore.coupon.domain.Coupon;
import com.bookworm.bookstore.coupon.domain.CouponRedemption;
import com.bookworm.bookstore.coupon.repository.CouponRedemptionRepository;
import com.bookworm.bookstore.coupon.repository.CouponRepository;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/**
 * BR-ORD-5: a coupon redemption is recorded at placement ({@code used_count + 1}) and released on cancellation
 * ({@code used_count - 1}); it is not released on return.
 */
@Component
public class CouponEventListener {

    private static final Logger log = LoggerFactory.getLogger(CouponEventListener.class);

    private final CouponRepository couponRepository;
    private final CouponRedemptionRepository redemptionRepository;
    private final OrderRepository orderRepository;
    private final Clock clock;

    public CouponEventListener(CouponRepository couponRepository, CouponRedemptionRepository redemptionRepository,
                               OrderRepository orderRepository, Clock clock) {
        this.couponRepository = couponRepository;
        this.redemptionRepository = redemptionRepository;
        this.orderRepository = orderRepository;
        this.clock = clock;
    }

    @EventListener
    public void onOrderPlaced(OrderPlacedEvent event) {
        if (event.couponId() == null) {
            return;
        }
        if (redemptionRepository.findByOrderId(event.orderId()).isPresent()) {
            return;
        }
        Coupon coupon = couponRepository.findById(event.couponId())
                .orElseThrow(() -> NotFoundException.of("Coupon", event.couponId()));
        CouponRedemption redemption = new CouponRedemption();
        redemption.setCoupon(coupon);
        redemption.setUserId(event.userId());
        redemption.setOrder(orderRepository.getReferenceById(event.orderId()));
        redemption.setDiscountAmount(event.couponDiscount());
        redemption.setRedeemedAt(Instant.now(clock));
        redemptionRepository.save(redemption);
        coupon.setUsedCount(coupon.getUsedCount() + 1);
        couponRepository.save(coupon);
        log.info("coupon redeemed code={} order={} user={}", coupon.getCode(), event.orderId(), event.userId());
    }

    @EventListener
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        if (event.to() != OrderStatus.CANCELLED) {
            return;
        }
        redemptionRepository.findByOrderId(event.orderId()).ifPresent(redemption -> {
            Coupon coupon = redemption.getCoupon();
            redemptionRepository.delete(redemption);
            coupon.setUsedCount(Math.max(0, coupon.getUsedCount() - 1));
            couponRepository.save(coupon);
            redemptionRepository.flush();
            log.info("coupon released code={} order={}", coupon.getCode(), event.orderId());
        });
    }
}
