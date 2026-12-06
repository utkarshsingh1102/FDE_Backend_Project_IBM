package com.bookworm.bookstore.coupon.web;

import com.bookworm.bookstore.coupon.dto.CouponPublicResponse;
import com.bookworm.bookstore.coupon.dto.CouponValidateRequest;
import com.bookworm.bookstore.coupon.dto.CouponValidationResponse;
import com.bookworm.bookstore.coupon.service.CouponService;
import com.bookworm.bookstore.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** FR-45 (public list) and FR-46 (validate against the caller's cart). */
@RestController
@RequestMapping("/api/v1/coupons")
public class CouponController {

    private final CouponService couponService;
    private final CurrentUser currentUser;

    public CouponController(CouponService couponService, CurrentUser currentUser) {
        this.couponService = couponService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public List<CouponPublicResponse> listActive() {
        return couponService.listAvailable();
    }

    @PostMapping("/validate")
    public CouponValidationResponse validate(@Valid @RequestBody CouponValidateRequest request) {
        return couponService.validate(currentUser.requireUserId(), request.code());
    }
}
