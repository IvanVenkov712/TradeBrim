package ivan.tradebrim.portfolio.integration;

import ivan.tradebrim.portfolio.domain.Portfolio;
import ivan.tradebrim.portfolio.dto.Order;
import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.dto.Trade;
import ivan.tradebrim.portfolio.enums.OrderDecision;
import ivan.tradebrim.portfolio.enums.OrderRejectionReason;
import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderState;
import ivan.tradebrim.portfolio.enums.OrderType;
import ivan.tradebrim.portfolio.exception.InvalidTradeException;
import ivan.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderExecutedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import ivan.tradebrim.portfolio.messaging.event.PortfolioCashShortfallDetectedEvent;
import ivan.tradebrim.portfolio.messaging.publisher.EventPublisher;
import ivan.tradebrim.portfolio.repository.AppliedTradeRepository;
import ivan.tradebrim.portfolio.repository.PortfolioRepository;
import ivan.tradebrim.portfolio.repository.PositionRepository;
import ivan.tradebrim.portfolio.repository.ProcessedEventRepository;
import ivan.tradebrim.portfolio.repository.ProcessedOrderRepository;
import ivan.tradebrim.portfolio.service.IdempotencyService;
import ivan.tradebrim.portfolio.service.OrderEventProcessingService;
import ivan.tradebrim.portfolio.service.OrderProcessingService;
import ivan.tradebrim.portfolio.service.PortfolioService;
import ivan.tradebrim.portfolio.service.PositionService;
import ivan.tradebrim.portfolio.service.PricesService;
import ivan.tradebrim.portfolio.support.PostgresTestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@DataJpaTest(properties = "app.order-rules.reservation-buffer=0.05")
@Import({
    PostgresTestcontainersConfiguration.class,
    OrderEventProcessingService.class, OrderProcessingService.class, IdempotencyService.class,
    PortfolioService.class, PositionService.class, PricesService.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@RecordApplicationEvents
class TradeSettlementIT {
    private final String asset = "ASSET-" + UUID.randomUUID();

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
    @MockitoBean
    private EventPublisher eventPublisher;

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
    void settlesBuyWithCashShortfallThenRejectsBuyAndAllowsSell(ApplicationEvents events) {
        var portfolio = createPortfolio("26.25");
        storeMarketPrice();
        var buy = reserve(portfolio, OrderSide.BUY, 2);
        var trade = trade(buy, 2, "14.00");

        settle(trade);

        assertCash(portfolio, "-1.75", "0");
        assertPosition(portfolio, 2, 0);
        assertThat(processedOrders.findById(buy.id()).orElseThrow().isExecuted()).isTrue();
        assertThat(events.stream(PortfolioCashShortfallDetectedEvent.class).toList())
            .singleElement().satisfies(shortfall -> {
                assertThat(shortfall.portfolioId()).isEqualTo(portfolio.getId());
                assertThat(shortfall.orderId()).isEqualTo(buy.id());
                assertThat(shortfall.tradeId()).isEqualTo(trade.tradeId());
                assertThat(shortfall.cashBalance()).isEqualByComparingTo("-1.75");
                assertThat(shortfall.shortfallAmount()).isEqualByComparingTo("1.75");
                assertThat(shortfall.currency()).isEqualTo("USD");
            });

        var nextBuy = submit(portfolio, OrderSide.BUY, 1);
        assertThat(processedOrders.findById(nextBuy.id()).orElseThrow().getDecision())
            .isEqualTo(OrderDecision.REJECTED);
        verify(eventPublisher).publish(argThat(event -> event instanceof OrderRejectedEvent rejected
            && rejected.orderId().equals(nextBuy.id())
            && rejected.rejectionReason() == OrderRejectionReason.INSUFFICIENT_CASH));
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
        verify(eventPublisher).publish(argThat(published -> published instanceof OrderApprovedEvent approved
            && approved.order().equals(buy)));
        verifyNoMoreInteractions(eventPublisher);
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

    private Portfolio createPortfolio(String cash) {
        return portfolios.save(new Portfolio(UUID.randomUUID(), "Trading", new BigDecimal(cash)));
    }

    private void storeMarketPrice() {
        prices.updatePrice(new PriceRecord(asset, new BigDecimal("12.50"), LocalDateTime.of(2026, 1, 1, 0, 0)));
    }

    private Order reserve(Portfolio portfolio, OrderSide side, long quantity) {
        var order = submit(portfolio, side, quantity);
        assertThat(processedOrders.findById(order.id()).orElseThrow().getDecision())
            .isEqualTo(OrderDecision.APPROVED);
        return order;
    }

    private Order submit(Portfolio portfolio, OrderSide side, long quantity) {
        var order = new Order(UUID.randomUUID(), portfolio.getUserId(), portfolio.getId(),
            BigInteger.valueOf(quantity), asset, side, OrderType.MARKET, OrderState.PENDING_APPROVEMENT);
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
