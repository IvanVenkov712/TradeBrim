package ivan.tradebrim.portfolio.repository;

import ivan.tradebrim.portfolio.domain.ProcessedOrder;
import ivan.tradebrim.portfolio.enums.OrderSide;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigInteger;
import java.util.Optional;
import java.util.UUID;

public interface ProcessedOrderRepository extends JpaRepository<ProcessedOrder, UUID> {
    @Query(value = """
        WITH inserted AS (
            INSERT INTO processed_orders (id, user_id, portfolio_id, quantity, asset, side, reserved_cash, reserved_quantity, executed, decision, created_at, updated_at)
            VALUES (:id, :userId, :portfolioId, :quantity, :asset, :side, 0, 0, FALSE, NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            ON CONFLICT (id) DO NOTHING
            RETURNING *
        )
        SELECT * FROM inserted
        """, nativeQuery = true
    )
    Optional<ProcessedOrder> insertIfNotExists(
        @Param("id") UUID id,
        @Param("userId") UUID userId,
        @Param("portfolioId") UUID portfolioId,
        @Param("quantity") BigInteger quantity,
        @Param("asset") String asset,
        @Param("side") OrderSide side
    );

    @Modifying
    @Query(value = """
        UPDATE ProcessedOrder p
        SET p.executed = TRUE
        WHERE p.id = :id AND NOT p.executed
        """
    )
    int testAndSetExecuted(@Param("id") UUID id);
}
