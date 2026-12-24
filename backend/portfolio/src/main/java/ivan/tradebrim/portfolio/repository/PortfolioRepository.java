package ivan.tradebrim.portfolio.repository;

import ivan.tradebrim.portfolio.domain.Portfolio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PortfolioRepository extends JpaRepository<Portfolio, UUID> {
    List<Portfolio> findByUserId(UUID userId);

    Optional<Portfolio> findByUserIdAndName(UUID userId, String name);

    boolean existsByIdAndUserId(UUID id, UUID userId);

    @Modifying
    @Query("""
        UPDATE Portfolio p
        SET p.reservedCash = p.reservedCash + :amount
        WHERE p.id = :portfolioId
            AND p.cash - p.reservedCash >= :amount
        """
    )
    int reserveCash(
        @Param("portfolioId") UUID portfolioId,
        @Param("amount") BigDecimal amount
    );

    @Modifying
    @Query("""
            UPDATE Portfolio p
            SET p.reservedCash = p.reservedCash - :amount
            WHERE p.id = :portfolioId
                AND p.reservedCash >= :amount
        """
    )
    int releaseCash(
        @Param("portfolioId") UUID portfolioId,
        @Param("amount") BigDecimal amount
    );

    @Modifying
    @Query("""
            UPDATE Portfolio p
            SET p.cash = p.cash + :amount
            WHERE p.id = :portfolioId
        """
    )
    int addCash(
        @Param("portfolioId") UUID portfolioId,
        @Param("amount") BigDecimal amount
    );

    @Query(value = """
        WITH debited AS (
            UPDATE portfolios
            SET cash = cash - :amount
            WHERE id = :portfolioId
            RETURNING cash
        )
        SELECT cash FROM debited
        """, nativeQuery = true
    )
    Optional<BigDecimal> withdrawCash(
        @Param("portfolioId") UUID portfolioId,
        @Param("amount") BigDecimal amount
    );

    @Modifying
    @Query("""
            UPDATE Portfolio p
            SET p.cash = p.cash + :amount
            WHERE p.id = :portfolioId
        """
    )
    int applyCashChange(
        @Param("portfolioId") UUID portfolioId,
        @Param("amount") BigDecimal amount
    );
}
