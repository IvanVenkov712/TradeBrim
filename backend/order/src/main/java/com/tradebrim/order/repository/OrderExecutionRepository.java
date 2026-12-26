package com.tradebrim.order.repository;

import com.tradebrim.order.domain.OrderExecution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;

public interface OrderExecutionRepository extends JpaRepository<OrderExecution, UUID> {
    @Modifying
    @NativeQuery(value = """
        INSERT INTO order_executions (trade_id, order_id, execution_price, execution_quantity)
        VALUES (
            :tradeId,
            :orderId,
            :executionPrice
            :executionQuantity
        )
        ON CONFLICT (trade_id) DO NOTHING
        """
    )
    int insertIfAbsent(
        @Param("tradeId") UUID tradeId,
        @Param("orderId") UUID orderId,
        @Param("executionPrice") BigDecimal executionPrice,
        @Param("executionQuantity") BigInteger executionQuantity
    );
}
