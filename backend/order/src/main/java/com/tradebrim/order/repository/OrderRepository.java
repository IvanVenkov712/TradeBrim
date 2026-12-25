package com.tradebrim.order.repository;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.enums.OrderState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID>, JpaSpecificationExecutor<Order> {
    @Modifying
    @Query("""
        UPDATE Order o
        SET o.state = :newState
        WHERE o.id = :orderId
            AND o.state = :expectedState
        """)
    int transitionState(
        @Param("orderId") UUID orderId,
        @Param("expectedState") OrderState expectedState,
        @Param("newState") OrderState newState
    );


}
