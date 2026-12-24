package ivan.tradebrim.portfolio.repository;

import ivan.tradebrim.portfolio.domain.Portfolio;
import ivan.tradebrim.portfolio.domain.Position;
import ivan.tradebrim.portfolio.support.PostgresTestcontainersConfiguration;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(showSql = false)
@Import(PostgresTestcontainersConfiguration.class)
class PositionRepositoryIT {
    private static final String ASSET = "AAPL";
    private static final BigInteger THREE = BigInteger.valueOf(3);
    private static final BigInteger SEVEN = BigInteger.valueOf(7);

    @Autowired
    private PositionRepository positions;
    @Autowired
    private PortfolioRepository portfolios;
    @Autowired
    private EntityManager entityManager;

    @Test
    void reservesByPortfolioAndAssetWithoutTouchingOtherPositions() {
        var portfolio = createPortfolio();
        var position = createPosition(portfolio, ASSET);
        var otherAsset = createPosition(portfolio, "MSFT");
        var otherPortfolio = createPosition(createPortfolio(), ASSET);
        assertThat(positions.reserveQuantity(position.getId(), THREE)).isEqualTo(1);

        assertThat(positions.reserveQuantity(portfolio.getId(), ASSET, SEVEN)).isEqualTo(1);
        assertThat(positions.reserveQuantity(portfolio.getId(), ASSET, BigInteger.ONE)).isZero();
        assertThat(positions.reserveQuantity(portfolio.getId(), "MISSING", BigInteger.ONE)).isZero();

        entityManager.clear();
        assertQuantity(position.getId(), BigInteger.TEN, BigInteger.TEN);
        assertQuantity(otherAsset.getId(), BigInteger.TEN, BigInteger.ZERO);
        assertQuantity(otherPortfolio.getId(), BigInteger.TEN, BigInteger.ZERO);
    }

    @Test
    void reservesByPositionIdOnlyWhileUnitsAreAvailable() {
        var position = createPosition(createPortfolio(), ASSET);

        assertThat(positions.reserveQuantity(position.getId(), BigInteger.TEN)).isEqualTo(1);
        assertThat(positions.reserveQuantity(position.getId(), BigInteger.ONE)).isZero();

        entityManager.clear();
        assertQuantity(position.getId(), BigInteger.TEN, BigInteger.TEN);
    }

    @Test
    void releasesOnlyReservedUnitsAndDoesNotChangeOwnedQuantity() {
        var portfolio = createPortfolio();
        var position = createPosition(portfolio, ASSET);
        assertThat(positions.reserveQuantity(portfolio.getId(), ASSET, THREE)).isEqualTo(1);

        assertThat(positions.releaseReservedQuantity(portfolio.getId(), ASSET, BigInteger.valueOf(4))).isZero();
        entityManager.clear();
        assertQuantity(position.getId(), BigInteger.TEN, THREE);
        assertThat(positions.releaseReservedQuantity(portfolio.getId(), ASSET, THREE)).isEqualTo(1);

        entityManager.clear();
        assertQuantity(position.getId(), BigInteger.TEN, BigInteger.ZERO);
    }

    @Test
    void addsQuantityByInsertingAndThenUpdatingTheSamePosition() {
        var portfolioId = createPortfolio().getId();
        assertThat(positions.addQuantity(portfolioId, ASSET, THREE)).isEqualTo(1);
        var inserted = positions.findByPortfolio_IdAndAsset(portfolioId, ASSET).orElseThrow();
        assertThat(inserted.getQuantity()).isEqualTo(THREE);
        assertThat(inserted.getReservedQuantity()).isZero();
        assertThat(positions.reserveQuantity(portfolioId, ASSET, BigInteger.TWO)).isEqualTo(1);

        assertThat(positions.addQuantity(portfolioId, ASSET, SEVEN)).isEqualTo(1);

        entityManager.clear();
        assertQuantity(inserted.getId(), BigInteger.TEN, BigInteger.TWO);
    }

    @Test
    void withdrawalRejectsMoreUnitsThanOwnedAndPreservesExistingReservations() {
        var portfolio = createPortfolio();
        var position = createPosition(portfolio, ASSET);
        assertThat(positions.reserveQuantity(portfolio.getId(), ASSET, THREE)).isEqualTo(1);

        assertThat(positions.withdrawQuantity(portfolio.getId(), ASSET, BigInteger.valueOf(11))).isZero();
        assertThat(positions.withdrawQuantity(portfolio.getId(), ASSET, SEVEN)).isEqualTo(1);
        entityManager.clear();
        assertQuantity(position.getId(), THREE, THREE);
    }

    private Portfolio createPortfolio() {
        return portfolios.saveAndFlush(new Portfolio(UUID.randomUUID(), "Trading", BigDecimal.ZERO));
    }

    private Position createPosition(Portfolio portfolio, String asset) {
        return positions.saveAndFlush(new Position(portfolio, asset, BigInteger.TEN));
    }

    private void assertQuantity(UUID positionId, BigInteger quantity, BigInteger reserved) {
        var position = positions.findById(positionId).orElseThrow();
        assertThat(position.getQuantity()).isEqualTo(quantity);
        assertThat(position.getReservedQuantity()).isEqualTo(reserved);
    }
}
