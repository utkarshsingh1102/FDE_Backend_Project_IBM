package com.bookworm.bookstore.payment.repository;

import com.bookworm.bookstore.payment.domain.Refund;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    List<Refund> findByPaymentIdOrderByCreatedAtAsc(Long paymentId);
}
