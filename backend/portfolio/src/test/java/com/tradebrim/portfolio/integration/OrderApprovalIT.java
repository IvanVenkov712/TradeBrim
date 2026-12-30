package com.tradebrim.portfolio.integration;

import com.tradebrim.portfolio.domain.Portfolio;
import com.tradebrim.portfolio.dto.Order;
import com.tradebrim.portfolio.dto.PriceRecord;
import com.tradebrim.portfolio.enums.OrderDecision;
import com.tradebrim.portfolio.enums.OrderRejectionReason;
import com.tradebrim.portfolio.enums.OrderSide;
import com.tradebrim.portfolio.enums.OrderState;
import com.tradebrim.portfolio.enums.OrderType;
import com.tradebrim.portfolio.messaging.event.Event;
import com.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import com.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import com.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import com.tradebrim.portfolio.messaging.publisher.EventPublisher;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@DataJpaTest(properties = "app.order-rules.reservation-buffer=0.05")
@Import({
    PostgresTestcontainersConfiguration.class,
    OrderEventProcessingService.class, OrderProcessingService.class, IdempotencyService.class,
    PortfolioService.class, PositionService.class, PricesService.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderApprovalIT {
    private final String asset = "ASSET-" + UUID.randomUUID();

    @Autowired
    private OrderEventProcessingService orderEventProcessingService;
    @Autowired
    private PortfolioRepository portfolios;
    @Autowired
    private PositionRepository positions;
    @Autowired
    private ProcessedOrderRepository processedOrders;
    @Autowired
    private ProcessedEventRepository processedEvents;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private PricesService pricesService;
    @Autowired
    private JdbcTemplate jdbc;
    @MockitoBean
    private EventPublisher eventPublisher;

    @Test
    void approvesBuyWhenAvailableCashExactlyCoversBufferedCost() {
        var portfolio = createPortfolio("36.25", "10.00");
        createPosition(portfolio);
        storePrice("12.50");
        var order = marketOrder(portfolio, OrderSide.BUY, 2);

        process(order);

        assertApproved(order, "26.25", 0);
        assertBalances(portfolio, "36.25", 3);
    }

    @Test
    void rejectsBuyWhenAvailableCashIsOneCentBelowBufferedCost() {
        var portfolio = createPortfolio("36.24", "10.00");
        createPosition(portfolio);
        storePrice("12.50");
        var order = marketOrder(portfolio, OrderSide.BUY, 2);

        process(order);

        assertRejected(order, OrderRejectionReason.INSUFFICIENT_CASH);
        assertBalances(portfolio, "10.00", 3);
    }

    @Test
    void rejectsBuyWhenMarketPriceIsMissing() {
        assertBuyRejectedForUnusablePrice();
    }

    @Test
    void rejectsBuyWhenMarketPriceIsZero() {
        jdbc.update("""
            INSERT INTO latest_market_prices (asset, price, event_time_epoch_seconds)
            VALUES (?, 0, ?)
            """, asset, Instant.parse("2026-01-01T00:00:00Z").getEpochSecond());

        assertBuyRejectedForUnusablePrice();
    }

    @Test
    void approvesSellWhenAvailableQuantityExactlyMatchesOrder() {
        var portfolio = createPortfolio("36.25", "10.00");
        createPosition(portfolio);
        var order = marketOrder(portfolio, OrderSide.SELL, 7);

        process(order);

        assertApproved(order, "0", 7);
        assertBalances(portfolio, "10.00", 10);
    }

    @Test
    void rejectsSellWhenRequestedQuantityExceedsAvailableQuantityByOne() {
        var portfolio = createPortfolio("36.25", "10.00");
        createPosition(portfolio);
        var order = marketOrder(portfolio, OrderSide.SELL, 8);

        process(order);

        assertRejected(order, OrderRejectionReason.INSUFFICIENT_POSITION);
        assertBalances(portfolio, "10.00", 3);
    }

    @Test
    void rejectsSellWhenPositionIsMissing() {
        var portfolio = createPortfolio("36.25", "10.00");
        var order = marketOrder(portfolio, OrderSide.SELL, 1);

        process(order);

        assertRejected(order, OrderRejectionReason.INSUFFICIENT_POSITION);
        assertCash(portfolio, "10.00");
        assertThat(positions.findByPortfolio_IdAndAsset(portfolio.getId(), asset)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(OrderSide.class)
    void rejectsOrderForAnotherUsersPortfolio(OrderSide side) {
        var portfolio = createPortfolio("36.25", "10.00");
        createPosition(portfolio);
        storePrice("12.50");
        var order = new Order(UUID.randomUUID(), UUID.randomUUID(), portfolio.getId(),
            BigInteger.TWO, asset, side, OrderType.MARKET, OrderState.PENDING_APPROVAL);

        process(order);

        assertRejected(order, OrderRejectionReason.PORTFOLIO_NOT_FOUND);
        assertBalances(portfolio, "10.00", 3);
    }

    @Test
    void concurrentBuysReserveTheAvailableCashOnlyOnce() throws Exception {
        var portfolio = createPortfolio("36.25", "10.00");
        createPosition(portfolio);
        storePrice("12.50");
        var first = marketOrder(portfolio, OrderSide.BUY, 2);
        var second = marketOrder(portfolio, OrderSide.BUY, 2);

        processConcurrently(first, second);

        assertOneApproval(first, second, OrderRejectionReason.INSUFFICIENT_CASH, "26.25", 0);
        assertBalances(portfolio, "36.25", 3);
    }

    @Test
    void concurrentSellsReserveTheAvailableUnitsOnlyOnce() throws Exception {
        var portfolio = createPortfolio("36.25", "10.00");
        createPosition(portfolio);
        var first = marketOrder(portfolio, OrderSide.SELL, 7);
        var second = marketOrder(portfolio, OrderSide.SELL, 7);

        processConcurrently(first, second);

        assertOneApproval(first, second, OrderRejectionReason.INSUFFICIENT_POSITION, "0", 7);
        assertBalances(portfolio, "10.00", 10);
    }

    @Test
    void repeatedCreatedEventsReserveAndPublishOnlyOnce() {
        var portfolio = createPortfolio("100.00", "10.00");
        createPosition(portfolio);
        storePrice("12.50");
        var order = marketOrder(portfolio, OrderSide.BUY, 2);
        var event = new OrderCreatedEvent(UUID.randomUUID(), order);
        var newEvent = new OrderCreatedEvent(UUID.randomUUID(), order);

        for (var delivery : List.of(event, event, newEvent)) {
            orderEventProcessingService.processOrderCreatedEvent(delivery);

            assertThat(processedEvents.existsById(delivery.eventId())).isTrue();
            assertBalances(portfolio, "36.25", 3);
        }
        assertApproved(order, "26.25", 0);
    }

    private void processConcurrently(Order first, Order second) throws Exception {
        var start = new CyclicBarrier(2);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var firstResult = workers.submit(() -> processInConcurrentTransaction(first, start));
            var secondResult = workers.submit(() -> processInConcurrentTransaction(second, start));
            firstResult.get(20, TimeUnit.SECONDS);
            secondResult.get(20, TimeUnit.SECONDS);
        }
    }

    private void processInConcurrentTransaction(Order order, CyclicBarrier start) {
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setTimeout(15);
        transaction.executeWithoutResult(status -> {
            jdbc.execute("SET LOCAL statement_timeout = '10s'");
            try {
                start.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Interrupted while starting concurrent orders", interrupted);
            } catch (BrokenBarrierException | TimeoutException failure) {
                throw new AssertionError("Both order transactions must reach the start barrier", failure);
            }
            process(order);
        });
    }

    private void assertOneApproval(Order first, Order second, OrderRejectionReason reason,
                                   String reservedCash, long reservedQuantity) {
        var captor = ArgumentCaptor.forClass(Event.class);
        verify(eventPublisher, times(2)).publish(captor.capture());
        var decisions = assertThat(captor.getAllValues());
        decisions.filteredOn(OrderApprovedEvent.class::isInstance)
            .singleElement().isInstanceOfSatisfying(OrderApprovedEvent.class, approved -> {
                var winner = approved.order();
                assertThat(winner).isIn(first, second);
                var loser = winner.equals(first) ? second : first;
                assertProcessedOrder(winner, OrderDecision.APPROVED, reservedCash, reservedQuantity);
                assertProcessedOrder(loser, OrderDecision.REJECTED, "0", 0);
                assertThat(captor.getAllValues()).filteredOn(OrderRejectedEvent.class::isInstance)
                    .singleElement().isInstanceOfSatisfying(OrderRejectedEvent.class, rejected -> {
                        assertThat(rejected.orderId()).isEqualTo(loser.id());
                        assertThat(rejected.userId()).isEqualTo(loser.userId());
                        assertThat(rejected.rejectionReason()).isEqualTo(reason);
                    });
            });
    }

    private void assertBuyRejectedForUnusablePrice() {
        var portfolio = createPortfolio("36.25", "10.00");
        createPosition(portfolio);
        var order = marketOrder(portfolio, OrderSide.BUY, 2);

        process(order);

        assertRejected(order, OrderRejectionReason.UNKNOWN_MARKET_PRICE);
        assertBalances(portfolio, "10.00", 3);
    }

    private Portfolio createPortfolio(String cash, String reservedCash) {
        var portfolio = new Portfolio(UUID.randomUUID(), "Trading", new BigDecimal(cash));
        portfolio.setReservedCash(new BigDecimal(reservedCash));
        return portfolios.save(portfolio);
    }

    private void createPosition(Portfolio portfolio) {
        jdbc.update("""
            INSERT INTO positions (portfolio_id, asset, quantity, reserved_quantity)
            VALUES (?, ?, 10, 3)
            """, portfolio.getId(), asset);
    }

    private void storePrice(String price) {
        pricesService.updatePrice(new PriceRecord(asset, new BigDecimal(price),
            Instant.parse("2026-01-01T00:00:00Z")));
    }

    private Order marketOrder(Portfolio portfolio, OrderSide side, long quantity) {
        return new Order(UUID.randomUUID(), portfolio.getUserId(), portfolio.getId(),
            BigInteger.valueOf(quantity), asset, side, OrderType.MARKET, OrderState.PENDING_APPROVAL);
    }

    private void process(Order order) {
        orderEventProcessingService.processOrderCreatedEvent(new OrderCreatedEvent(UUID.randomUUID(), order));
    }

    private void assertApproved(Order order, String reservedCash, long reservedQuantity) {
        var event = publishedEvent();
        assertThat(event).isInstanceOfSatisfying(OrderApprovedEvent.class,
            approved -> assertThat(approved.order()).isEqualTo(order));
        assertProcessedOrder(order, OrderDecision.APPROVED, reservedCash, reservedQuantity);
    }

    private void assertRejected(Order order, OrderRejectionReason reason) {
        var event = publishedEvent();
        assertThat(event).isInstanceOfSatisfying(OrderRejectedEvent.class, rejected -> {
            assertThat(rejected.orderId()).isEqualTo(order.id());
            assertThat(rejected.userId()).isEqualTo(order.userId());
            assertThat(rejected.rejectionReason()).isEqualTo(reason);
        });
        assertProcessedOrder(order, OrderDecision.REJECTED, "0", 0);
    }

    private Event publishedEvent() {
        var captor = ArgumentCaptor.forClass(Event.class);
        verify(eventPublisher).publish(captor.capture());
        verifyNoMoreInteractions(eventPublisher);
        return captor.getValue();
    }

    private void assertProcessedOrder(Order order, OrderDecision decision, String reservedCash, long reservedQuantity) {
        var processed = processedOrders.findById(order.id()).orElseThrow();
        assertThat(processed.getDecision()).isEqualTo(decision);
        assertThat(processed.getReservedCash()).isEqualByComparingTo(reservedCash);
        assertThat(processed.getReservedQuantity()).isEqualTo(BigInteger.valueOf(reservedQuantity));
        assertThat(processed.isExecuted()).isFalse();
    }

    private void assertBalances(Portfolio portfolio, String reservedCash, long reservedQuantity) {
        assertCash(portfolio, reservedCash);
        var position = positions.findByPortfolio_IdAndAsset(portfolio.getId(), asset).orElseThrow();
        assertThat(position.getQuantity()).isEqualTo(BigInteger.TEN);
        assertThat(position.getReservedQuantity()).isEqualTo(BigInteger.valueOf(reservedQuantity));
    }

    private void assertCash(Portfolio portfolio, String reservedCash) {
        var stored = portfolios.findById(portfolio.getId()).orElseThrow();
        assertThat(stored.getCash()).isEqualByComparingTo(portfolio.getCash());
        assertThat(stored.getReservedCash()).isEqualByComparingTo(reservedCash);
    }
}
