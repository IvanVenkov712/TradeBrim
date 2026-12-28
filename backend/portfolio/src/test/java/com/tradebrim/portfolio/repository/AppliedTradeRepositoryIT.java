package com.tradebrim.portfolio.repository;

import com.tradebrim.portfolio.domain.Portfolio;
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
class AppliedTradeRepositoryIT {
    @Autowired
    private AppliedTradeRepository trades;
    @Autowired
    private ProcessedOrderRepository orders;
    @Autowired
    private PortfolioRepository portfolios;
    @Autowired
    private EntityManager entityManager;

    @Test
    void returnsNewTradeAndKeepsOriginalOrderWhenTradeIdConflicts() {
        var tradeId = UUID.randomUUID();
        var portfolio = portfolios.saveAndFlush(new Portfolio(UUID.randomUUID(), "Trading", BigDecimal.TEN));
        var orderId = createOrder(portfolio);
        var otherOrderId = createOrder(portfolio);

        var inserted = trades.insertIfNotExists(tradeId, orderId).orElseThrow();
        assertThat(inserted.getId()).isEqualTo(tradeId);
        assertThat(inserted.getOrder().getId()).isEqualTo(orderId);
        assertThat(trades.insertIfNotExists(tradeId, orderId)).isEmpty();
        assertThat(trades.insertIfNotExists(tradeId, otherOrderId)).isEmpty();

        entityManager.clear();
        assertThat(trades.findById(tradeId).orElseThrow().getOrder().getId()).isEqualTo(orderId);
    }

    private UUID createOrder(Portfolio portfolio) {
        return orders.insertIfNotExists(UUID.randomUUID(), portfolio.getUserId(), portfolio.getId(),
            BigInteger.ONE, "AAPL", "BUY", OrderType.MARKET.name()).orElseThrow().getId();
    }
}
