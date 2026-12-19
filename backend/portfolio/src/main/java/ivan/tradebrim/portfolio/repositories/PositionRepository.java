package ivan.tradebrim.portfolio.repositories;

import ivan.tradebrim.portfolio.domain.Position;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

public interface PositionRepository extends JpaRepository<Position, Long> {

    List<Position> findByPortfolioId(Long portfolioId);

    Optional<Position> findByPortfolioAndAsset(Long portfolioId, String asset);

    @Modifying
    @Query("""
        UPDATE Position p
        SET p.reservedQuantity = p.reservedQuantity + :quantity
        WHERE p.id = :positionId
            AND p.quantity - p.reservedQuantity >= :quantity
        """
    )
    int reserveQuantity(
        @Param("positionId") Long positionId,
        @Param("quantity") BigInteger quantity
    );

    @Modifying
    @Query(value = """
        UPDATE positions
        SET reserved_quantity = reserved_quantity + :quantity
        WHERE portfolio_id = :portfolioId AND asset = :asset
            AND p.quantity - p.reservedQuantity >= :quantity
        """, nativeQuery = true
    )
    int reserveQuantity(
        @Param("portfolioId") Long portfolioId,
        @Param("asset")  String asset,
        @Param("quantity") BigInteger quantity
    );
}
