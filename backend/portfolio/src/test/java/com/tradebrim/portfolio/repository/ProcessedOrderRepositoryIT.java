package com.tradebrim.portfolio.repository;

import com.tradebrim.portfolio.domain.Portfolio;
import com.tradebrim.portfolio.enums.OrderSide;
import com.tradebrim.portfolio.enums.OrderType;
import com.tradebrim.portfolio.support.PostgresTestcontainersConfiguration;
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
class ProcessedOrderRepositoryIT {
    @Autowired
    private ProcessedOrderRepository orders;
    @Autowired
    private PortfolioRepository portfolios;
    @Autowired
    private EntityManager entityManager;

    @Test
    void returnsNewOrderAndPreservesItOnDuplicateId() {
        var orderId = UUID.randomUUID();
        var portfolio = createPortfolio();

        var inserted = orders.insertIfNotExists(orderId, portfolio.getUserId(), portfolio.getId(),
            BigInteger.TWO, "AAPL", "BUY", OrderType.MARKET.name()).orElseThrow();
        assertThat(inserted.getId()).isEqualTo(orderId);
        assertThat(inserted.getDecision()).isNull();
        assertThat(inserted.getReservedCash()).isZero();
        assertThat(inserted.getReservedQuantity()).isZero();
        assertThat(inserted.isExecuted()).isFalse();
        assertThat(orders.insertIfNotExists(orderId, portfolio.getUserId(), portfolio.getId(),
            BigInteger.ONE, "MSFT", "SELL", OrderType.MARKET.name())).isEmpty();

        entityManager.clear();
        var stored = orders.findById(orderId).orElseThrow();
        assertThat(stored.getUserId()).isEqualTo(portfolio.getUserId());
        assertThat(stored.getPortfolio().getId()).isEqualTo(portfolio.getId());
        assertThat(stored.getQuantity()).isEqualTo(BigInteger.TWO);
        assertThat(stored.getAsset()).isEqualTo("AAPL");
        assertThat(stored.getSide()).isEqualTo(OrderSide.BUY);
        assertThat(stored.getType()).isEqualTo(OrderType.MARKET);
    }

    @Test
    void setsExecutedOnlyOnTheFirstUpdateOfAnExistingOrder() {
        var orderId = UUID.randomUUID();
        var portfolio = createPortfolio();
        orders.insertIfNotExists(orderId, portfolio.getUserId(), portfolio.getId(),
            BigInteger.ONE, "AAPL", "BUY", OrderType.MARKET.name()).orElseThrow();

        assertThat(orders.testAndSetExecuted(orderId)).isEqualTo(1);
        assertThat(orders.testAndSetExecuted(orderId)).isZero();
        assertThat(orders.testAndSetExecuted(UUID.randomUUID())).isZero();

        entityManager.clear();
        assertThat(orders.findById(orderId).orElseThrow().isExecuted()).isTrue();
    }

    private Portfolio createPortfolio() {
        return portfolios.saveAndFlush(new Portfolio(UUID.randomUUID(), "Trading", BigDecimal.TEN));
    }
}
