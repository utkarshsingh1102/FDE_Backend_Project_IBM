package com.bookworm.bookstore.order.service;

import com.bookworm.bookstore.catalog.domain.BookFormat;
import com.bookworm.bookstore.common.events.OrderAddressChangedEvent;
import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.exception.NotFoundException;
import com.bookworm.bookstore.common.exception.RequestValidationException;
import com.bookworm.bookstore.common.pricing.DeliveryEstimator;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.pricing.PricingCalculator;
import com.bookworm.bookstore.common.pricing.StorePolicySnapshot;
import com.bookworm.bookstore.common.util.MoneyUtil;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.domain.ShippingAddress;
import com.bookworm.bookstore.order.dto.OrderResponse;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.shipping.domain.ShippingZone;
import com.bookworm.bookstore.user.domain.Address;
import com.bookworm.bookstore.user.repository.AddressRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;

/** Customer cancel / return / address change (FR-54..56) and admin status moves (FR-58). */
@Service
public class OrderCommandService {

    private static final Logger log = LoggerFactory.getLogger(OrderCommandService.class);
    private static final Set<OrderStatus> ADMIN_TARGETS =
            EnumSet.of(OrderStatus.SHIPPED, OrderStatus.DELIVERED, OrderStatus.CANCELLED, OrderStatus.RETURNED);

    private final OrderRepository orderRepository;
    private final AddressRepository addressRepository;
    private final OrderStatusService orderStatusService;
    private final OrderMapper orderMapper;
    private final PolicyProvider policyProvider;
    private final PricingCalculator pricingCalculator;
    private final DeliveryEstimator deliveryEstimator;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public OrderCommandService(OrderRepository orderRepository, AddressRepository addressRepository,
                               OrderStatusService orderStatusService, OrderMapper orderMapper,
                               PolicyProvider policyProvider, PricingCalculator pricingCalculator,
                               DeliveryEstimator deliveryEstimator, ApplicationEventPublisher events,
                               Clock clock) {
        this.orderRepository = orderRepository;
        this.addressRepository = addressRepository;
        this.orderStatusService = orderStatusService;
        this.orderMapper = orderMapper;
        this.policyProvider = policyProvider;
        this.pricingCalculator = pricingCalculator;
        this.deliveryEstimator = deliveryEstimator;
        this.events = events;
        this.clock = clock;
    }

    /** BR-ORD-2: status check first (INVALID_ORDER_STATE), then the window (CANCELLATION_WINDOW_EXPIRED). */
    @Transactional
    public OrderResponse cancel(Long userId, Long orderId, String reason) {
        Order order = requireOwn(userId, orderId);
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT && order.getStatus() != OrderStatus.CONFIRMED) {
            throw new BusinessRuleException(ErrorCode.INVALID_ORDER_STATE,
                    "Order " + order.getOrderNumber() + " cannot be cancelled in status " + order.getStatus());
        }
        StorePolicySnapshot policy = policyProvider.current();
        if (Instant.now(clock).isAfter(OrderMapper.cancelDeadline(order, policy))) {
            throw new BusinessRuleException(ErrorCode.CANCELLATION_WINDOW_EXPIRED, "Orders can only be cancelled within "
                    + policy.cancellationWindowHours() + " hours of placement");
        }
        order.setCancellationReason(blankToNull(reason));
        orderStatusService.transition(order, OrderStatus.CANCELLED, userId,
                reason == null || reason.isBlank() ? "Cancelled by customer" : reason.trim());
        return reload(orderId);
    }

    /** BR-ORD-3: DELIVERED only (INVALID_ORDER_STATE), within the return window (RETURN_WINDOW_EXPIRED). */
    @Transactional
    public OrderResponse requestReturn(Long userId, Long orderId, String reason) {
        Order order = requireOwn(userId, orderId);
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new BusinessRuleException(ErrorCode.INVALID_ORDER_STATE,
                    "Only delivered orders can be returned; order " + order.getOrderNumber() + " is "
                            + order.getStatus());
        }
        StorePolicySnapshot policy = policyProvider.current();
        Instant deadline = OrderMapper.returnDeadline(order, policy);
        if (deadline == null || Instant.now(clock).isAfter(deadline)) {
            throw new BusinessRuleException(ErrorCode.RETURN_WINDOW_EXPIRED,
                    "Orders can only be returned within " + policy.returnWindowDays() + " days of delivery");
        }
        order.setReturnReason(reason.trim());
        orderStatusService.transition(order, OrderStatus.RETURN_REQUESTED, userId, reason.trim());
        return reload(orderId);
    }

    /**
     * FR-54: PENDING_PAYMENT → re-price the delivery charge (tax unchanged) and total; CONFIRMED → allowed only when
     * the delivery charge stays the same (else ADDRESS_CHANGE_REPRICES_ORDER); any other status → INVALID_ORDER_STATE.
     * Publishes {@link OrderAddressChangedEvent} so an existing forward shipment follows the new destination.
     */
    @Transactional
    public OrderResponse changeAddress(Long userId, Long orderId, Long addressId) {
        Order order = requireOwn(userId, orderId);
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT && order.getStatus() != OrderStatus.CONFIRMED) {
            throw new BusinessRuleException(ErrorCode.INVALID_ORDER_STATE, "The delivery address of order "
                    + order.getOrderNumber() + " can no longer be changed (status " + order.getStatus() + ")");
        }
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> NotFoundException.of("Address", addressId));
        StorePolicySnapshot policy = policyProvider.current();
        boolean allDigital = order.getItems().stream().allMatch(i -> i.getFormat() == BookFormat.EBOOK);
        ShippingZone zone = deliveryEstimator.resolveZone(address.getPincode(), policy.warehousePincode(), allDigital);
        BigDecimal newCharge = pricingCalculator.deliveryCharge(order.getSubtotal(), allDigital, zone, policy);
        if (order.getStatus() == OrderStatus.CONFIRMED) {
            if (newCharge.compareTo(order.getDeliveryCharge()) != 0) {
                throw new BusinessRuleException(ErrorCode.ADDRESS_CHANGE_REPRICES_ORDER,
                        "Changing the address would change the delivery charge from Rs "
                                + order.getDeliveryCharge().toPlainString() + " to Rs " + newCharge.toPlainString());
            }
        } else {
            order.setDeliveryCharge(newCharge);
            order.setTotalAmount(MoneyUtil.scale(order.getTaxableAmount().add(order.getTaxAmount()).add(newCharge)));
        }
        int maxDays = order.getItems().stream().filter(i -> i.getFormat() != BookFormat.EBOOK)
                .mapToInt(i -> i.getBook().getDeliveryDays()).max().orElse(0);
        order.setShippingAddress(ShippingAddress.from(address));
        order.setShippingZone(zone);
        order.setEstimatedDeliveryDate(deliveryEstimator.estimate(maxDays, zone));
        orderRepository.saveAndFlush(order);
        events.publishEvent(new OrderAddressChangedEvent(order.getId(), userId, address.getPincode(), zone,
                order.getEstimatedDeliveryDate()));
        log.info("order id={} address changed zone={} deliveryCharge={} total={}", orderId, zone,
                order.getDeliveryCharge(), order.getTotalAmount());
        return orderMapper.toResponse(order);
    }

    /** FR-58: SHIPPED, DELIVERED, CANCELLED (no window), RETURNED; other targets → 400; illegal moves → 422. */
    @Transactional
    public OrderResponse adminUpdateStatus(Long adminUserId, Long orderId, OrderStatus target, String note) {
        if (!ADMIN_TARGETS.contains(target)) {
            throw RequestValidationException.of("status", "must be one of SHIPPED, DELIVERED, CANCELLED, RETURNED");
        }
        Order order = orderRepository.findById(orderId).orElseThrow(() -> NotFoundException.of("Order", orderId));
        String cleanNote = blankToNull(note);
        if (target == OrderStatus.CANCELLED && order.getStatus().canTransitionTo(OrderStatus.CANCELLED)) {
            order.setCancellationReason(cleanNote == null ? "Cancelled by store" : cleanNote);
        }
        orderStatusService.transition(order, target, adminUserId, cleanNote == null ? defaultNote(target) : cleanNote);
        return reload(orderId);
    }

    private Order requireOwn(Long userId, Long orderId) {
        return orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> NotFoundException.of("Order", orderId));
    }

    private OrderResponse reload(Long orderId) {
        return orderMapper.toResponse(orderRepository.findById(orderId).orElseThrow());
    }

    private static String defaultNote(OrderStatus target) {
        return switch (target) {
            case SHIPPED -> "Handed to BookWorm Express";
            case DELIVERED -> "Delivered";
            case CANCELLED -> "Cancelled by store";
            case RETURNED -> "Return received";
            default -> null;
        };
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
