package com.bookworm.bookstore.shipping.repository;

import com.bookworm.bookstore.shipping.domain.Shipment;

import com.bookworm.bookstore.shipping.domain.ShipmentType;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    List<Shipment> findByOrderIdOrderByCreatedAtAscIdAsc(Long orderId);

    Optional<Shipment> findByTrackingNumber(String trackingNumber);

    Optional<Shipment> findFirstByOrderIdAndType(Long orderId, ShipmentType type);
}
