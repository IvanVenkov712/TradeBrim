package ivan.tradebrim.portfolio.repositories;

import ivan.tradebrim.portfolio.domain.Portfolio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigInteger;
import java.util.List;
import java.util.UUID;

public interface PortfolioRepository extends JpaRepository<Portfolio, UUID> {
    List<Portfolio> findByUserId(UUID userId);

    @Modifying
    @Query("""
        UPDATE Portfolio p
        SET p.reservedCash = p.reservedCash + :amount
        WHERE a.id = :portfolioId
            AND p.cash - p.reserved_cash >= :amount
        """
    )
    int reserveCash(
        @Param("portfolioId")  UUID portfolioId,
        @Param("amount") BigInteger amount
    );
}
