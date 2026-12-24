package ivan.tradebrim.portfolio.repository;

import ivan.tradebrim.portfolio.domain.Portfolio;
import ivan.tradebrim.portfolio.support.PostgresTestcontainersConfiguration;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(showSql = false)
@Import(PostgresTestcontainersConfiguration.class)
class PortfolioRepositoryIT {
    @Autowired
    private PortfolioRepository portfolios;
    @Autowired
    private EntityManager entityManager;

    @Test
    void reservesExactlyTheAvailableCashAndRejectsAnAdditionalCent() {
        var portfolioId = createPortfolio("100.00", "30.00");

        assertThat(portfolios.reserveCash(portfolioId, new BigDecimal("70.00"))).isEqualTo(1);
        assertThat(portfolios.reserveCash(portfolioId, new BigDecimal("0.01"))).isZero();

        var stored = reload(portfolioId);
        assertThat(stored.getCash()).isEqualByComparingTo("100.00");
        assertThat(stored.getReservedCash()).isEqualByComparingTo("100.00");
    }

    @Test
    void releasesOnlyCashThatWasReserved() {
        var portfolioId = createPortfolio("100.00", "30.00");

        assertThat(portfolios.releaseCash(portfolioId, new BigDecimal("30.01"))).isZero();
        assertThat(reload(portfolioId).getReservedCash()).isEqualByComparingTo("30.00");
        assertThat(portfolios.releaseCash(portfolioId, new BigDecimal("30.00"))).isEqualTo(1);

        var stored = reload(portfolioId);
        assertThat(stored.getCash()).isEqualByComparingTo("100.00");
        assertThat(stored.getReservedCash()).isZero();
    }

    @Test
    void withdrawalReturnsTheNewBalanceEvenWhenItIsNegative() {
        var portfolioId = createPortfolio("20.00", "5.00");

        assertThat(portfolios.withdrawCash(portfolioId, new BigDecimal("21.25")))
            .hasValueSatisfying(balance -> assertThat(balance).isEqualByComparingTo("-1.25"));

        var stored = reload(portfolioId);
        assertThat(stored.getCash()).isEqualByComparingTo("-1.25");
        assertThat(stored.getReservedCash()).isEqualByComparingTo("5.00");
    }

    @Test
    void withdrawalReturnsEmptyWhenNoPortfolioMatches() {
        assertThat(portfolios.withdrawCash(UUID.randomUUID(), BigDecimal.ONE)).isEmpty();
    }

    private UUID createPortfolio(String cash, String reservedCash) {
        var portfolio = new Portfolio(UUID.randomUUID(), "Trading", new BigDecimal(cash));
        portfolio.setReservedCash(new BigDecimal(reservedCash));
        return portfolios.saveAndFlush(portfolio).getId();
    }

    private Portfolio reload(UUID portfolioId) {
        entityManager.clear();
        return portfolios.findById(portfolioId).orElseThrow();
    }
}
