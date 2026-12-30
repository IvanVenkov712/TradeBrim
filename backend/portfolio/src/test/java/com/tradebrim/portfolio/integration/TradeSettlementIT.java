package com.tradebrim.portfolio.integration;

import com.tradebrim.portfolio.domain.Portfolio;
import com.tradebrim.portfolio.dto.Order;
import com.tradebrim.portfolio.dto.PriceRecord;
import com.tradebrim.portfolio.dto.Trade;
import com.tradebrim.portfolio.enums.OrderDecision;
import com.tradebrim.portfolio.enums.OrderRejectionReason;
import com.tradebrim.portfolio.enums.OrderSide;
import com.tradebrim.portfolio.enums.OrderState;
import com.tradebrim.portfolio.enums.OrderType;
import com.tradebrim.portfolio.exception.InvalidTradeException;
import com.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import com.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import com.tradebrim.portfolio.messaging.event.OrderExecutedEvent;
import com.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import com.tradebrim.portfolio.messaging.event.PortfolioCashShortfallDetectedEvent;
import com.tradebrim.portfolio.messaging.publisher.OutboxEventPublisher;
import com.tradebrim.portfolio.repository.AppliedTradeRepository;
import com.tradebrim.portfolio.repository.OutboxRepository;
import com.tradebrim.portfolio.repository.PortfolioRepository;
import com.tradebrim.portfolio.repository.PositionRepository;
import com.tradebrim.portfolio.repository.ProcessedEventRepository;
import com.tradebrim.portfolio.repository.ProcessedOrderRepository;
import com.tradebrim.portfolio.service.IdempotencyService;
import com.tradebrim.portfolio.service.OrderEventProcessingService;
import com.tradebrim.portfolio.service.OrderProcessingService;
import com.tradebrim.portfolio.service.PortfolioService;
import com.tradebrim.portfolio.service.PositionService;
import com.tradebrim.portfolio.service.PricesService;
import com.tradebrim.portfolio.support.PostgresTestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

@DataJpaTest(properties = "app.order-rules.reservation-buffer=0.05")
@Import({
    PostgresTestcontainersConfiguration.class, OutboxEventPublisher.class, ObjectMapper.class,
    OrderEventProcessingService.class, OrderProcessingService.class, IdempotencyService.class,
    PortfolioService.class, PositionService.class, PricesService.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class TradeSettlementIT {
    private final String asset = "ASSET-" + UUID.randomUUID();

    @Autowired
    private OutboxRepository outbox;
    @Autowired
    private ObjectMapper mapper;
    @Autowired
    private OrderEventProcessingService orderEvents;
    @Autowired
    private PortfolioRepository portfolios;
    @Autowired
    private PositionRepository positions;
    @Autowired
    private ProcessedOrderRepository processedOrders;
    @Autowired
    private ProcessedEventRepository processedEvents;
    @Autowired
    private AppliedTradeRepository appliedTrades;
    @Autowired
    private PricesService prices;
    @MockitoSpyBean
    private PositionService positionService;

    @Test
    void settlesFirstBuyAtExecutionPriceAndKeepsOtherCashReservation() {
        var portfolio = createPortfolio("100.00");
        storeMarketPrice();
        var buy = reserve(portfolio, OrderSide.BUY, 2);
        var otherBuy = reserve(portfolio, OrderSide.BUY, 1);
        assertThat(positions.findByPortfolio_IdAndAsset(portfolio.getId(), asset)).isEmpty();
        assertCash(portfolio, "100.00", "39.375");

        settle(trade(buy, 2, "14.00"));

        assertCash(portfolio, "72.00", "13.125");
        assertPosition(portfolio, 2, 0);
        assertThat(processedOrders.findById(buy.id()).orElseThrow().isExecuted()).isTrue();
        assertPendingReservation(otherBuy, "13.125", 0);
    }

    @Test
    void settlesSellAtExecutionPriceAndKeepsOtherQuantityReservation() {
        var portfolio = createPortfolio("100.00");
        positionService.addQuantity(portfolio.getId(), asset, BigInteger.TEN);
        storeMarketPrice();
        var sell = reserve(portfolio, OrderSide.SELL, 2);
        var otherSell = reserve(portfolio, OrderSide.SELL, 3);
        assertPosition(portfolio, 10, 5);

        settle(trade(sell, 2, "14.00"));

        assertCash(portfolio, "128.00", "0");
        assertPosition(portfolio, 8, 3);
        assertThat(processedOrders.findById(sell.id()).orElseThrow().isExecuted()).isTrue();
        assertPendingReservation(otherSell, "0", 3);
    }

    @Test
    void settlesBuyWithCashShortfallThenRejectsBuyAndAllowsSell() {
        var portfolio = createPortfolio("26.25");
        storeMarketPrice();
        var buy = reserve(portfolio, OrderSide.BUY, 2);
        var trade = trade(buy, 2, "14.00");

        settle(trade);

        assertCash(portfolio, "-1.75", "0");
        assertPosition(portfolio, 2, 0);
        assertThat(processedOrders.findById(buy.id()).orElseThrow().isExecuted()).isTrue();
        assertThat(outbox.findAll())
            .filteredOn(row -> portfolio.getId().toString().equals(row.getKey()))
            .singleElement().satisfies(row -> {
                assertThat(row.getTopic()).isEqualTo("portfolio-events");
                assertThat(row.getType()).isEqualTo("portfolio-cash-shortfall-detected");
                var shortfall = mapper.treeToValue(row.getPayload(), PortfolioCashShortfallDetectedEvent.class);
                assertThat(row.getId()).isEqualTo(shortfall.eventId());
                assertThat(shortfall.portfolioId()).isEqualTo(portfolio.getId());
                assertThat(shortfall.orderId()).isEqualTo(buy.id());
                assertThat(shortfall.tradeId()).isEqualTo(trade.tradeId());
                assertThat(shortfall.userId()).isEqualTo(trade.userId());
                assertThat(shortfall.cashBalance()).isEqualByComparingTo("-1.75");
                assertThat(shortfall.shortfallAmount()).isEqualByComparingTo("1.75");
                assertThat(shortfall.currency()).isEqualTo("USD");
            });

        var nextBuy = submit(portfolio, OrderSide.BUY, 1);
        assertThat(processedOrders.findById(nextBuy.id()).orElseThrow().getDecision())
            .isEqualTo(OrderDecision.REJECTED);
        var rejected = decisionFor(nextBuy.id(), OrderRejectedEvent.class);
        assertThat(rejected.orderId()).isEqualTo(nextBuy.id());
        assertThat(rejected.userId()).isEqualTo(nextBuy.userId());
        assertThat(rejected.rejectionReason()).isEqualTo(OrderRejectionReason.INSUFFICIENT_CASH);
        var sell = reserve(portfolio, OrderSide.SELL, 2);

        assertPendingReservation(sell, "0", 2);
        assertCash(portfolio, "-1.75", "0");
        assertPosition(portfolio, 2, 2);
    }

    @Test
    void rejectsMismatchedExecutionAndPreservesCashPositionAndReservation() {
        var portfolio = createPortfolio("100.00");
        positionService.addQuantity(portfolio.getId(), asset, BigInteger.TEN);
        var sell = reserve(portfolio, OrderSide.SELL, 2);
        var otherSell = reserve(portfolio, OrderSide.SELL, 3);
        var mismatchedTrade = trade(sell, 11, "14.00");

        assertThatThrownBy(() -> settle(mismatchedTrade)).isInstanceOf(InvalidTradeException.class);

        assertCash(portfolio, "100.00", "0");
        assertPosition(portfolio, 10, 5);
        assertPendingReservation(sell, "0", 2);
        assertPendingReservation(otherSell, "0", 3);
    }

    @Test
    void repeatedExecutedEventsApplyTheTradeOnlyOnce() {
        var portfolio = createPortfolio("100.00");
        storeMarketPrice();
        var buy = reserve(portfolio, OrderSide.BUY, 2);
        var trade = trade(buy, 2, "14.00");
        var event = new OrderExecutedEvent(UUID.randomUUID(), trade);
        var newEvent = new OrderExecutedEvent(UUID.randomUUID(), trade);

        for (var delivery : List.of(event, event, newEvent)) {
            orderEvents.processOrderExecutedEvent(delivery);

            assertCash(portfolio, "72.00", "0");
            assertPosition(portfolio, 2, 0);
            assertThat(processedEvents.existsById(delivery.eventId())).isTrue();
            assertThat(appliedTrades.existsById(trade.tradeId())).isTrue();
            assertThat(processedOrders.findById(buy.id()).orElseThrow().isExecuted()).isTrue();
        }
        assertThat(decisionFor(buy.id(), OrderApprovedEvent.class).order()).isEqualTo(buy);
        assertThat(outbox.findAll()).filteredOn(row -> portfolio.getId().toString().equals(row.getKey()))
            .isEmpty();
    }

    @Test
    void rollsBackSettlementAfterPositionWriteAndRetriesSameEvent() {
        var portfolio = createPortfolio("100.00");
        positionService.addQuantity(portfolio.getId(), asset, BigInteger.valueOf(5));
        storeMarketPrice();
        var buy = reserve(portfolio, OrderSide.BUY, 2);
        var trade = trade(buy, 2, "14.00");
        var event = new OrderExecutedEvent(UUID.randomUUID(), trade);
        var settlementFailure = new IllegalStateException("Injected failure after writing the position");
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw settlementFailure;
        }).doCallRealMethod().when(positionService).addQuantity(portfolio.getId(), asset, BigInteger.TWO);

        assertThatThrownBy(() -> orderEvents.processOrderExecutedEvent(event)).isSameAs(settlementFailure);

        assertCash(portfolio, "100.00", "26.25");
        assertPosition(portfolio, 5, 0);
        assertPendingReservation(buy, "26.25", 0);
        assertThat(processedEvents.existsById(event.eventId())).isFalse();
        assertThat(appliedTrades.existsById(trade.tradeId())).isFalse();

        orderEvents.processOrderExecutedEvent(event);

        assertCash(portfolio, "72.00", "0");
        assertPosition(portfolio, 7, 0);
        assertThat(processedOrders.findById(buy.id()).orElseThrow().isExecuted()).isTrue();
        assertThat(processedEvents.existsById(event.eventId())).isTrue();
        assertThat(appliedTrades.existsById(trade.tradeId())).isTrue();
    }

    private <T> T decisionFor(UUID orderId, Class<T> type) {
        var rows = outbox.findAll().stream()
            .filter(row -> orderId.toString().equals(row.getKey()))
            .toList();
        assertThat(rows).hasSize(1);
        return mapper.treeToValue(rows.getFirst().getPayload(), type);
    }

    private Portfolio createPortfolio(String cash) {
        return portfolios.save(new Portfolio(UUID.randomUUID(), "Trading", new BigDecimal(cash)));
    }

    private void storeMarketPrice() {
        prices.updatePrice(new PriceRecord(asset, new BigDecimal("12.50"), Instant.parse("2026-01-01T00:00:00Z")));
    }

    private Order reserve(Portfolio portfolio, OrderSide side, long quantity) {
        var order = submit(portfolio, side, quantity);
        assertThat(processedOrders.findById(order.id()).orElseThrow().getDecision())
            .isEqualTo(OrderDecision.APPROVED);
        return order;
    }

    private Order submit(Portfolio portfolio, OrderSide side, long quantity) {
        var order = new Order(UUID.randomUUID(), portfolio.getUserId(), portfolio.getId(),
            BigInteger.valueOf(quantity), asset, side, OrderType.MARKET, OrderState.PENDING_APPROVAL);
        orderEvents.processOrderCreatedEvent(new OrderCreatedEvent(UUID.randomUUID(), order));
        return order;
    }

    private Trade trade(Order order, long executionQuantity, String executionPrice) {
        return new Trade(UUID.randomUUID(), order.id(), order.userId(), order.portfolioId(), order.asset(), order.side(),
            order.quantity(), BigInteger.valueOf(executionQuantity), new BigDecimal(executionPrice));
    }

    private void settle(Trade trade) {
        orderEvents.processOrderExecutedEvent(new OrderExecutedEvent(UUID.randomUUID(), trade));
    }

    private void assertCash(Portfolio portfolio, String cash, String reservedCash) {
        var stored = portfolios.findById(portfolio.getId()).orElseThrow();
        assertThat(stored.getCash()).isEqualByComparingTo(cash);
        assertThat(stored.getReservedCash()).isEqualByComparingTo(reservedCash);
    }

    private void assertPosition(Portfolio portfolio, long quantity, long reservedQuantity) {
        var stored = positions.findByPortfolio_IdAndAsset(portfolio.getId(), asset).orElseThrow();
        assertThat(stored.getQuantity()).isEqualTo(BigInteger.valueOf(quantity));
        assertThat(stored.getReservedQuantity()).isEqualTo(BigInteger.valueOf(reservedQuantity));
    }

    private void assertPendingReservation(Order order, String reservedCash, long reservedQuantity) {
        var stored = processedOrders.findById(order.id()).orElseThrow();
        assertThat(stored.getDecision()).isEqualTo(OrderDecision.APPROVED);
        assertThat(stored.isExecuted()).isFalse();
        assertThat(stored.getReservedCash()).isEqualByComparingTo(reservedCash);
        assertThat(stored.getReservedQuantity()).isEqualTo(BigInteger.valueOf(reservedQuantity));
    }
}
