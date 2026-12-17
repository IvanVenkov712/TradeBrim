package ivan.tradebrim.portfolio.repository;

import ivan.tradebrim.portfolio.domain.Portfolio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigInteger;
import java.util.List;

public interface PortfolioRepository extends JpaRepository<Portfolio, Long> {
    List<Portfolio> findByUserId(Long id);

    @Modifying
    @Query("""
        UPDATE Portfolio p
        SET p.reservedCash = p.reservedCash + :amount
        WHERE a.id = :portfolioId
            AND p.cash - p.reserved_cash >= :amount
        """
    )
    int reserveCash(
        @Param("portfolioId")  Long portfolioId,
        @Param("amount") BigInteger amount
    );
}
