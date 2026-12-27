package com.tradebrim.execution.repository;

import com.tradebrim.execution.domain.ApprovedOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigInteger;
import java.util.Optional;
import java.util.UUID;

public interface ApprovedOrderRepository extends JpaRepository<ApprovedOrder, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM ApprovedOrder o WHERE o.id = :orderId")
    Optional<ApprovedOrder> findByIdForUpdate(
        @Param("orderId") UUID orderId
    );

    @Modifying
    @NativeQuery("""
        INSERT INTO approved_orders (id, user_id, portfolio_id, quantity, asset, side, type, state)
        VALUES (
            :id,
            :userId,
            :portfolioId,
            :quantity,
            :asset,
            :side,
            :type,
            'PENDING_EXECUTION'
        )
        ON CONFLICT DO NOTHING
        """
    )
    int insertIfAbsent(
        @Param("id") UUID id,
        @Param("userId") UUID userId,
        @Param("portfolioId") UUID portfolioId,
        @Param("quantity") BigInteger quantity,
        @Param("asset") String asset,
        @Param("side") String side,
        @Param("type") String type
    );
}
