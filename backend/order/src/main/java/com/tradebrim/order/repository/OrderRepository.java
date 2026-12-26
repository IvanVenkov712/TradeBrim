package com.tradebrim.order.repository;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.enums.OrderType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigInteger;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID>, JpaSpecificationExecutor<Order> {
    /**
     * Acquires a pessimistic write lock on the order row. An order already managed by the
     * current persistence context can retain stale state. Use this query for the first load
     * in a transaction, or refresh the managed order under the write lock before using its state.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :orderId")
    Optional<Order> findByIdForUpdate(@Param("orderId") UUID orderId);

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

    Optional<Order> findByUserIdAndIdempotencyKey(UUID userId, UUID idempotencyKey);

    @Modifying
    @Query(value = """
        INSERT INTO orders(user_id, portfolio_id, quantity, asset, side, type, state, idempotency_key)
        VALUES (:userId, :portfolioId, :quantity, :asset, :side, :type, 'PENDING_APPROVAL', :idempotencyKey)
        ON CONFLICT (user_id, idempotency_key) DO NOTHING
        """, nativeQuery = true
    )
    int insertIfAbsent(
        @Param("userId") UUID userId,
        @Param("portfolioId") UUID portfolioId,
        @Param("quantity") BigInteger quantity,
        @Param("asset") String asset,
        @Param("side") OrderSide side,
        @Param("type") OrderType type,
        @Param("idempotencyKey") UUID idempotencyKey
    );
}
