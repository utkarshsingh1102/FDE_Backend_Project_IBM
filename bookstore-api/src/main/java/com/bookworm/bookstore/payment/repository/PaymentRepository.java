package com.bookworm.bookstore.payment.repository;

import com.bookworm.bookstore.payment.domain.Payment;

import com.bookworm.bookstore.payment.domain.PaymentStatus;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByOrderIdOrderByInitiatedAtDescIdDesc(Long orderId);

    Optional<Payment> findByIdAndUserId(Long id, Long userId);

    Optional<Payment> findFirstByOrderIdAndStatusOrderByCompletedAtDesc(Long orderId, PaymentStatus status);
}
