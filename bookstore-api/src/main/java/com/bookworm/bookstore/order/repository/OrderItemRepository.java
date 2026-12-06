package com.bookworm.bookstore.order.repository;

import com.bookworm.bookstore.order.domain.OrderItem;

import com.bookworm.bookstore.order.domain.OrderStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    /** True when the user has an order in one of {@code statuses} that contains the book. */
    @Query("select count(oi) > 0 from OrderItem oi where oi.order.user.id = :userId and oi.book.id = :bookId "
            + "and oi.order.status in :statuses")
    boolean hasPurchased(@Param("userId") Long userId, @Param("bookId") Long bookId,
                         @Param("statuses") Collection<OrderStatus> statuses);
}
