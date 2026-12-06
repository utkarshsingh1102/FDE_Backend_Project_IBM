package com.bookworm.bookstore.coupon.repository;

import com.bookworm.bookstore.coupon.domain.Coupon;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CouponRepository extends JpaRepository<Coupon, Long> {

    Optional<Coupon> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    /** Active coupons valid at {@code now} whose total usage limit (if any) is not exhausted. */
    @Query("select c from Coupon c where c.active = true and c.validFrom <= :now and c.validTo >= :now "
            + "and (c.usageLimit is null or c.usedCount < c.usageLimit) order by c.id")
    List<Coupon> findAvailable(@Param("now") Instant now);
}
