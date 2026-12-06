package com.bookworm.bookstore.shipping.service;

import com.bookworm.bookstore.common.events.OrderAddressChangedEvent;
import com.bookworm.bookstore.common.events.OrderStatusChangedEvent;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.pricing.DeliveryEstimator;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.common.util.ReferenceGenerator;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.shipping.domain.Shipment;
import com.bookworm.bookstore.shipping.domain.ShipmentStatus;
import com.bookworm.bookstore.shipping.domain.ShipmentType;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import com.bookworm.bookstore.shipping.dto.ShipmentResponse;
import com.bookworm.bookstore.shipping.repository.ShipmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** FR-71/72: shipments follow the order lifecycle (02 §3.1); owners (or ADMIN) can list and track them. */
@Service
public class ShipmentService {

    private static final Logger log = LoggerFactory.getLogger(ShipmentService.class);
    /** BR-SHP-3: return pickup ETA = today + 3 days (Sunday → Monday). */
    static final int RETURN_PICKUP_DAYS = 3;

    private final ShipmentRepository shipmentRepository;
    private final OrderRepository orderRepository;
    private final DeliveryEstimator deliveryEstimator;
    private final Clock clock;

    public ShipmentService(ShipmentRepository shipmentRepository, OrderRepository orderRepository,
                           DeliveryEstimator deliveryEstimator, Clock clock) {
        this.shipmentRepository = shipmentRepository;
        this.orderRepository = orderRepository;
        this.deliveryEstimator = deliveryEstimator;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ShipmentResponse> listForOrder(Long orderId, Long userId, boolean admin) {
        Optional<Order> order = admin ? orderRepository.findById(orderId)
                : orderRepository.findByIdAndUserId(orderId, userId);
        order.orElseThrow(() -> NotFoundException.of("Order", orderId));
        return shipmentRepository.findByOrderIdOrderByCreatedAtAscIdAsc(orderId).stream()
                .map(ShipmentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ShipmentResponse track(String trackingNumber, Long userId, boolean admin) {
        return shipmentRepository.findByTrackingNumber(trackingNumber)
                .filter(s -> admin || s.getOrder().getUser().getId().equals(userId))
                .map(ShipmentResponse::from)
                .orElseThrow(() -> new NotFoundException("Shipment " + trackingNumber + " not found"));
    }

    /** Keeps shipments in sync with an order status change (idempotent where cheap). */
    @Transactional
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        if (event.to() == null) {
            return;
        }
        Instant at = event.at() != null ? event.at() : Instant.now(clock);
        switch (event.to()) {
            case CONFIRMED -> createForward(event.orderId());
            case SHIPPED -> forward(event.orderId()).ifPresent(s -> {
                if (s.getStatus() == ShipmentStatus.CREATED) {
                    s.setStatus(ShipmentStatus.IN_TRANSIT);
                    s.setShippedAt(at);
                    save(s);
                }
            });
            case DELIVERED -> forward(event.orderId()).ifPresent(s -> {
                if (s.getStatus() == ShipmentStatus.CREATED || s.getStatus() == ShipmentStatus.IN_TRANSIT) {
                    if (s.getShippedAt() == null) {
                        s.setShippedAt(at);
                    }
                    s.setStatus(ShipmentStatus.DELIVERED);
                    s.setDeliveredAt(at);
                    save(s);
                }
            });
            case CANCELLED -> forward(event.orderId()).ifPresent(s -> {
                if (s.getStatus() == ShipmentStatus.CREATED || s.getStatus() == ShipmentStatus.IN_TRANSIT) {
                    s.setStatus(ShipmentStatus.CANCELLED);
                    s.setCancelledAt(at);
                    save(s);
                }
            });
            case RETURN_REQUESTED -> createReturn(event.orderId());
            case RETURNED -> shipmentRepository.findFirstByOrderIdAndType(event.orderId(), ShipmentType.RETURN)
                    .ifPresent(s -> {
                        if (s.getStatus() != ShipmentStatus.DELIVERED && s.getStatus() != ShipmentStatus.CANCELLED) {
                            if (s.getShippedAt() == null) {
                                s.setShippedAt(at);
                            }
                            s.setStatus(ShipmentStatus.DELIVERED);
                            s.setDeliveredAt(at);
                            save(s);
                        }
                    });
            default -> {
                // PENDING_PAYMENT: nothing to ship
            }
        }
    }

    /**
     * FR-54: the order's delivery address changed. A forward shipment that has not been dispatched yet (CREATED)
     * follows the new destination pincode, zone and ETA; dispatched or closed shipments are left untouched.
     */
    @Transactional
    public void onOrderAddressChanged(OrderAddressChangedEvent event) {
        forward(event.orderId()).ifPresent(s -> {
            if (s.getStatus() != ShipmentStatus.CREATED) {
                log.warn("shipment orderId={} status={} not re-routed after address change", event.orderId(),
                        s.getStatus());
                return;
            }
            s.setDestinationPincode(event.pincode());
            if (event.zone() != null) {
                s.setZone(event.zone());
                s.setCarrier(event.zone() == ShippingZone.DIGITAL ? ShippingQuoteService.DIGITAL_CARRIER
                        : ShippingQuoteService.CARRIER);
            }
            s.setEstimatedDeliveryDate(event.estimatedDeliveryDate());
            save(s);
        });
    }

    private void createForward(Long orderId) {
        if (forward(orderId).isPresent()) {
            return;
        }
        Order order = load(orderId);
        Shipment s = new Shipment();
        s.setOrder(order);
        s.setType(ShipmentType.FORWARD);
        s.setStatus(ShipmentStatus.CREATED);
        s.setZone(order.getShippingZone());
        s.setCarrier(order.getShippingZone() == ShippingZone.DIGITAL ? ShippingQuoteService.DIGITAL_CARRIER
                : ShippingQuoteService.CARRIER);
        s.setShippingCharge(MoneyUtil.scale(order.getDeliveryCharge()));
        s.setDestinationPincode(order.getShippingAddress().getPincode());
        s.setEstimatedDeliveryDate(order.getEstimatedDeliveryDate());
        s.setTrackingNumber(uniqueTrackingNumber());
        save(s);
    }

    private void createReturn(Long orderId) {
        if (shipmentRepository.findFirstByOrderIdAndType(orderId, ShipmentType.RETURN).isPresent()) {
            return;
        }
        Order order = load(orderId);
        Shipment s = new Shipment();
        s.setOrder(order);
        s.setType(ShipmentType.RETURN);
        s.setStatus(ShipmentStatus.CREATED);
        s.setZone(order.getShippingZone());
        s.setCarrier(ShippingQuoteService.CARRIER);
        s.setShippingCharge(MoneyUtil.ZERO);
        s.setDestinationPincode(order.getShippingAddress().getPincode());
        // LOCAL adds no zone days: today + 3, shifted off Sunday by the estimator.
        s.setEstimatedDeliveryDate(deliveryEstimator.estimate(RETURN_PICKUP_DAYS, ShippingZone.LOCAL));
        s.setTrackingNumber(uniqueTrackingNumber());
        save(s);
    }

    private Optional<Shipment> forward(Long orderId) {
        return shipmentRepository.findFirstByOrderIdAndType(orderId, ShipmentType.FORWARD);
    }

    private Order load(Long orderId) {
        return orderRepository.findById(orderId).orElseThrow(() -> NotFoundException.of("Order", orderId));
    }

    private void save(Shipment s) {
        shipmentRepository.save(s);
        log.info("shipment orderId={} type={} status={} tracking={}", s.getOrder().getId(), s.getType(),
                s.getStatus(), s.getTrackingNumber());
    }

    private String uniqueTrackingNumber() {
        String tracking;
        do {
            tracking = ReferenceGenerator.trackingNumber();
        } while (shipmentRepository.findByTrackingNumber(tracking).isPresent());
        return tracking;
    }
}
