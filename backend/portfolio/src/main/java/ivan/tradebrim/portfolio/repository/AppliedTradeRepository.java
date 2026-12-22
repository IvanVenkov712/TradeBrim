package ivan.tradebrim.portfolio.repository;

import ivan.tradebrim.portfolio.domain.AppliedTrade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AppliedTradeRepository extends JpaRepository<AppliedTrade, UUID> {

    @Query(
        value = """
        WITH inserted AS (
            INSERT INTO applied_trades (id, order_id)
            VALUES (:id, :orderId)
            ON CONFLICT (id) DO NOTHING
            RETURNING *
        )
        SELECT * FROM inserted
        """, nativeQuery = true
    )
    Optional<AppliedTrade> insertIfNotExists(
        @Param("id") UUID id,
        @Param("orderId") UUID orderId
    );
}
