package com.bookworm.bookstore.order.service;

import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.pricing.DeliveryEstimator;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.pricing.PricingCalculator;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.support.MutableClock;
import com.bookworm.bookstore.support.TestPolicies;
import com.bookworm.bookstore.user.repository.AddressRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static com.bookworm.bookstore.order.service.OrderTestData.ORDER_ID;
import static com.bookworm.bookstore.order.service.OrderTestData.USER_ID;
import static com.bookworm.bookstore.order.service.OrderTestData.order;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** UT-ORD-03: cancellation (BR-ORD-2) and return (BR-ORD-3) window boundaries. */
class OrderCommandServiceTest {

    OrderRepository orderRepository = mock(OrderRepository.class);
    OrderStatusService statusService = mock(OrderStatusService.class);
    PolicyProvider policyProvider = mock(PolicyProvider.class);
    MutableClock clock = new MutableClock();
    OrderCommandService service = new OrderCommandService(orderRepository, mock(AddressRepository.class),
            statusService, mock(OrderMapper.class), policyProvider, new PricingCalculator(),
            new DeliveryEstimator(clock), mock(ApplicationEventPublisher.class), clock);

    @BeforeEach
    void setUp() {
        when(policyProvider.current()).thenReturn(TestPolicies.defaultPolicy());
    }

    private Order given(OrderStatus status) {
        Order o = order(status, MutableClock.BASE);
        when(orderRepository.findByIdAndUserId(ORDER_ID, USER_ID)).thenReturn(Optional.of(o));
        when(orderRepository.findById(ORDER_ID)).thenReturn(Optional.of(o));
        return o;
    }

    @Test
    void cancelExactlyAt48HoursIsAllowed() {
        Order o = given(OrderStatus.CONFIRMED);
        clock.advance(Duration.ofHours(48));
        service.cancel(USER_ID, ORDER_ID, "  Ordered by mistake ");
        verify(statusService).transition(o, OrderStatus.CANCELLED, USER_ID, "Ordered by mistake");
        assertThat(o.getCancellationReason()).isEqualTo("Ordered by mistake");
    }

    @Test
    void cancelOneSecondAfterWindowIsRejected() {
        given(OrderStatus.PENDING_PAYMENT);
        clock.advance(Duration.ofHours(48).plusSeconds(1));
        assertThatThrownBy(() -> service.cancel(USER_ID, ORDER_ID, null))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.CANCELLATION_WINDOW_EXPIRED));
        verifyNoInteractions(statusService);
    }

    @Test
    void cancelShippedIsInvalidStateEvenInsideWindow() {
        given(OrderStatus.SHIPPED);
        assertThatThrownBy(() -> service.cancel(USER_ID, ORDER_ID, null))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.INVALID_ORDER_STATE));
    }

    @Test
    void statusIsCheckedBeforeWindow() {
        given(OrderStatus.DELIVERED);
        clock.advance(Duration.ofDays(30));
        assertThatThrownBy(() -> service.cancel(USER_ID, ORDER_ID, null))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.INVALID_ORDER_STATE));
    }

    @Test
    void returnExactlyAtSevenDaysIsAllowed() {
        Order o = given(OrderStatus.DELIVERED);
        Instant delivered = MutableClock.BASE.plus(Duration.ofDays(1));
        o.setDeliveredAt(delivered);
        clock.setInstant(delivered.plus(Duration.ofDays(7)));
        service.requestReturn(USER_ID, ORDER_ID, "Damaged cover");
        verify(statusService).transition(eq(o), eq(OrderStatus.RETURN_REQUESTED), eq(USER_ID), anyString());
        assertThat(o.getReturnReason()).isEqualTo("Damaged cover");
    }

    @Test
    void returnOneSecondLateIsRejected() {
        Order o = given(OrderStatus.DELIVERED);
        o.setDeliveredAt(MutableClock.BASE);
        clock.setInstant(MutableClock.BASE.plus(Duration.ofDays(7)).plusSeconds(1));
        assertThatThrownBy(() -> service.requestReturn(USER_ID, ORDER_ID, "Damaged cover"))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.RETURN_WINDOW_EXPIRED));
    }

    @Test
    void returnOfNonDeliveredIsInvalidState() {
        given(OrderStatus.SHIPPED);
        assertThatThrownBy(() -> service.requestReturn(USER_ID, ORDER_ID, "Damaged cover"))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.INVALID_ORDER_STATE));
        verify(orderRepository).findByIdAndUserId(any(), any());
    }
}
