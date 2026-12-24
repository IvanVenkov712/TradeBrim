package ivan.tradebrim.portfolio.integration;

import ivan.tradebrim.portfolio.domain.Portfolio;
import ivan.tradebrim.portfolio.dto.Order;
import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.enums.OrderDecision;
import ivan.tradebrim.portfolio.enums.OrderRejectionReason;
import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderState;
import ivan.tradebrim.portfolio.enums.OrderType;
import ivan.tradebrim.portfolio.messaging.event.Event;
import ivan.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import ivan.tradebrim.portfolio.messaging.publisher.EventPublisher;
import ivan.tradebrim.portfolio.repository.PortfolioRepository;
import ivan.tradebrim.portfolio.repository.PositionRepository;
import ivan.tradebrim.portfolio.repository.ProcessedOrderRepository;
import ivan.tradebrim.portfolio.service.IdempotencyService;
import ivan.tradebrim.portfolio.service.OrderEventProcessingService;
import ivan.tradebrim.portfolio.service.OrderProcessingService;
import ivan.tradebrim.portfolio.service.PortfolioService;
import ivan.tradebrim.portfolio.service.PositionService;
import ivan.tradebrim.portfolio.service.PricesService;
import ivan.tradebrim.portfolio.support.PostgresTestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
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
        storePrice("0");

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
            BigInteger.TWO, asset, side, OrderType.MARKET, OrderState.PENDING_APPROVEMENT);

        process(order);

        assertRejected(order, OrderRejectionReason.PORTFOLIO_NOT_FOUND);
        assertBalances(portfolio, "10.00", 3);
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
            LocalDateTime.of(2026, 1, 1, 0, 0)));
    }

    private Order marketOrder(Portfolio portfolio, OrderSide side, long quantity) {
        return new Order(UUID.randomUUID(), portfolio.getUserId(), portfolio.getId(),
            BigInteger.valueOf(quantity), asset, side, OrderType.MARKET, OrderState.PENDING_APPROVEMENT);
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
