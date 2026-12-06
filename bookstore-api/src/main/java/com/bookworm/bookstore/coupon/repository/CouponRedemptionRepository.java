package com.bookworm.bookstore.coupon.repository;

import com.bookworm.bookstore.coupon.domain.CouponRedemption;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, Long> {

    long countByCouponIdAndUserId(Long couponId, Long userId);

    Optional<CouponRedemption> findByOrderId(Long orderId);
}
