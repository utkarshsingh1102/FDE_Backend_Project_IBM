package com.bookworm.bookstore.order.service;

import com.bookworm.bookstore.catalog.repository.BookRepository;
import com.bookworm.bookstore.common.events.OrderStatusChangedEvent;
import com.bookworm.bookstore.common.exception.BusinessRuleException;
import com.bookworm.bookstore.common.exception.ErrorCode;
import com.bookworm.bookstore.common.pricing.PolicyProvider;
import com.bookworm.bookstore.common.pricing.PricingCalculator;
import com.bookworm.bookstore.order.domain.Order;
import com.bookworm.bookstore.order.domain.OrderStatus;
import com.bookworm.bookstore.order.domain.OrderStatusHistory;
import com.bookworm.bookstore.order.repository.OrderRepository;
import com.bookworm.bookstore.support.MutableClock;
import com.bookworm.bookstore.support.TestPolicies;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;

import static com.bookworm.bookstore.order.service.OrderTestData.BOOK_A;
import static com.bookworm.bookstore.order.service.OrderTestData.BOOK_B;
import static com.bookworm.bookstore.order.service.OrderTestData.ORDER_ID;
import static com.bookworm.bookstore.order.service.OrderTestData.USER_ID;
import static com.bookworm.bookstore.order.service.OrderTestData.order;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** UT-ORD-02: transition side effects (BR-ORD-1, BR-ORD-4, BR-PRC-8). */
class OrderStatusServiceTest {

    OrderRepository orderRepository = mock(OrderRepository.class);
    BookRepository bookRepository = mock(BookRepository.class);
    PolicyProvider policyProvider = mock(PolicyProvider.class);
    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    MutableClock clock = new MutableClock();
    OrderStatusService service = new OrderStatusService(orderRepository, bookRepository, new PricingCalculator(),
            policyProvider, events, clock);

    @BeforeEach
    void setUp() {
        when(policyProvider.current()).thenReturn(TestPolicies.defaultPolicy());
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void confirmedSetsTimestampPointsCopiesSoldAndPublishes() {
        Order o = order(OrderStatus.PENDING_PAYMENT, MutableClock.BASE);
        clock.advance(Duration.ofMinutes(2));
        Long id = service.transition(o, OrderStatus.CONFIRMED, null, "Payment successful");

        assertThat(id).isEqualTo(ORDER_ID);
        assertThat(o.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(o.getConfirmedAt()).isEqualTo(MutableClock.BASE.plus(Duration.ofMinutes(2)));
        assertThat(o.getPointsEarned()).isEqualTo(4);
        verify(bookRepository).incrementCopiesSold(BOOK_A, 1);
        verify(bookRepository).incrementCopiesSold(BOOK_B, 2);
        verify(bookRepository, never()).incrementStock(anyLong(), anyInt());

        OrderStatusHistory h = o.getStatusHistory().get(0);
        assertThat(h.getFromStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(h.getToStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(h.getChangedByUserId()).isNull();
        assertThat(h.getNote()).isEqualTo("Payment successful");

        ArgumentCaptor<OrderStatusChangedEvent> event = ArgumentCaptor.forClass(OrderStatusChangedEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue()).isEqualTo(new OrderStatusChangedEvent(ORDER_ID, USER_ID,
                OrderStatus.PENDING_PAYMENT, OrderStatus.CONFIRMED, MutableClock.BASE.plus(Duration.ofMinutes(2))));
    }

    @Test
    void cancelledFromConfirmedRestoresStockAndDecrementsCopiesSold() {
        Order o = order(OrderStatus.CONFIRMED, MutableClock.BASE);
        service.transition(o, OrderStatus.CANCELLED, USER_ID, "Changed my mind");
        assertThat(o.getCancelledAt()).isEqualTo(MutableClock.BASE);
        verify(bookRepository).incrementStock(BOOK_A, 1);
        verify(bookRepository).incrementStock(BOOK_B, 2);
        verify(bookRepository).decrementCopiesSold(BOOK_A, 1);
        verify(bookRepository).decrementCopiesSold(BOOK_B, 2);
    }

    @Test
    void cancelledFromPendingOnlyRestoresStock() {
        Order o = order(OrderStatus.PENDING_PAYMENT, MutableClock.BASE);
        service.transition(o, OrderStatus.CANCELLED, USER_ID, null);
        verify(bookRepository).incrementStock(BOOK_A, 1);
        verify(bookRepository, never()).decrementCopiesSold(anyLong(), anyInt());
    }

    @Test
    void returnedRestoresStockAndDecrementsCopiesSold() {
        Order o = order(OrderStatus.RETURN_REQUESTED, MutableClock.BASE);
        service.transition(o, OrderStatus.RETURNED, 1L, null);
        assertThat(o.getReturnedAt()).isEqualTo(MutableClock.BASE);
        verify(bookRepository).incrementStock(BOOK_B, 2);
        verify(bookRepository).decrementCopiesSold(BOOK_B, 2);
    }

    @Test
    void illegalTransitionIsRejectedWithoutSideEffects() {
        Order o = order(OrderStatus.PENDING_PAYMENT, MutableClock.BASE);
        assertThatThrownBy(() -> service.transition(o, OrderStatus.SHIPPED, 1L, null))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.INVALID_STATUS_TRANSITION));
        Order delivered = order(OrderStatus.CONFIRMED, MutableClock.BASE);
        assertThatThrownBy(() -> service.transition(delivered, OrderStatus.DELIVERED, 1L, null))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(o.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(o.getStatusHistory()).isEmpty();
        verifyNoInteractions(bookRepository, events);
    }
}
