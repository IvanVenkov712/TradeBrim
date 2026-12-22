package ivan.tradebrim.portfolio.repository;

import ivan.tradebrim.portfolio.domain.Position;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PositionRepository extends JpaRepository<Position, UUID> {

    List<Position> findByPortfolioId(UUID portfolioId);

    Optional<Position> findByPortfolio_IdAndAsset(UUID portfolioId, String asset);

    @Modifying
    @Query("""
        UPDATE Position p
        SET p.reservedQuantity = p.reservedQuantity + :quantity
        WHERE p.id = :positionId
            AND p.quantity - p.reservedQuantity >= :quantity
        """
    )
    int reserveQuantity(
        @Param("positionId") UUID positionId,
        @Param("quantity") BigInteger quantity
    );

    @Modifying
    @Query(value = """
        UPDATE positions
        SET reserved_quantity = reserved_quantity + :quantity
        WHERE portfolio_id = :portfolioId AND asset = :asset
            AND quantity - reserved_quantity >= :quantity
        """, nativeQuery = true
    )
    int reserveQuantity(
        @Param("portfolioId") UUID portfolioId,
        @Param("asset") String asset,
        @Param("quantity") BigInteger quantity
    );

    @Modifying
    @Query(value = """  
        UPDATE positions
        SET reserved_quantity = reserved_quantity - :quantity
        WHERE portfolio_id = :portfolioId AND asset = :asset
            AND reserved_quantity >= :quantity
        """, nativeQuery = true
    )
    int releaseReservedQuantity(
        @Param("portfolioId") UUID portfolioId,
        @Param("asset") String asset,
        @Param("quantity") BigInteger quantity
    );

    @Modifying
    @Query(value = """
        INSERT INTO positions (portfolio_id, asset, quantity)
        VALUES (:portfolioId, :asset, :quantity)
        ON CONFLICT (portfolio_id, asset)
        DO UPDATE SET quantity = positions.quantity + EXCLUDED.quantity
        """, nativeQuery = true
    )
    int addQuantity(UUID portfolioId, String asset, BigInteger quantity);

    @Modifying
    @Query(value = """
        UPDATE positions
        SET quantity = quantity - :quantity
        WHERE portfolio_id = :portfolioId AND asset = :asset AND quantity >= :quantity
        """, nativeQuery = true
    )
    int withdrawQuantity(UUID portfolioId, String asset, BigInteger quantity);

    void deleteByPortfolioId(UUID portfolioId);
}
