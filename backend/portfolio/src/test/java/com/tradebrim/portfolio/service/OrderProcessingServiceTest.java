package com.tradebrim.portfolio.service;

import com.tradebrim.portfolio.domain.AppliedTrade;
import com.tradebrim.portfolio.domain.Portfolio;
import com.tradebrim.portfolio.domain.ProcessedOrder;
import com.tradebrim.portfolio.dto.Order;
import com.tradebrim.portfolio.dto.Trade;
import com.tradebrim.portfolio.enums.OrderDecision;
import com.tradebrim.portfolio.enums.OrderRejectionReason;
import com.tradebrim.portfolio.enums.OrderSide;
import com.tradebrim.portfolio.enums.OrderState;
import com.tradebrim.portfolio.enums.OrderType;
import com.tradebrim.portfolio.exception.InvalidTradeException;
import com.tradebrim.portfolio.exception.TradeForExecutedOrderException;
import com.tradebrim.portfolio.messaging.event.Event;
import com.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import com.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import com.tradebrim.portfolio.messaging.event.PortfolioCashShortfallDetectedEvent;
import com.tradebrim.portfolio.messaging.publisher.EventPublisher;
import com.tradebrim.portfolio.repository.AppliedTradeRepository;
import com.tradebrim.portfolio.repository.ProcessedOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderProcessingServiceTest {
    private static final String ASSET = "AAPL";
    private static final BigInteger QUANTITY = BigInteger.TWO;
    private static final BigDecimal BUY_RESERVATION = new BigDecimal("26.25");
    private static final BigDecimal EXECUTION_TOTAL = new BigDecimal("28.00");

    private final UUID portfolioId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @Mock
    private EventPublisher eventPublisher;
    @Mock
    private ApplicationEventPublisher applicationEvents;
    @Mock
    private PortfolioService portfolios;
    @Mock
    private PositionService positions;
    @Mock
    private PricesService prices;
    @Mock
    private ProcessedOrderRepository processedOrders;
    @Mock
    private AppliedTradeRepository appliedTrades;
    @Mock
    private AppliedTrade appliedTrade;

    private OrderProcessingService service;

    @BeforeEach
    void setUp() {
        service = new OrderProcessingService(eventPublisher, applicationEvents, portfolios, positions,
            prices, processedOrders, appliedTrades);
        ReflectionTestUtils.setField(service, "reservationBuffer", new BigDecimal("0.05"));
    }

    @Test
    void approvesBuyAndRecordsBufferedCashReservation() {
        var order = order(OrderSide.BUY, OrderType.MARKET);
        var processed = registerNewOrder(order);
        when(portfolios.existsByIdAndUserId(portfolioId, userId)).thenReturn(true);
        when(prices.findUsablePrice(ASSET)).thenReturn(Optional.of(new BigDecimal("12.50")));
        when(portfolios.tryReserveCash(eq(portfolioId), argThat(amount -> amount.compareTo(BUY_RESERVATION) == 0)))
            .thenReturn(true);

        service.processCreatedOrder(order);

        assertApproved(order, processed);
        assertThat(processed.getReservedCash()).isEqualByComparingTo(BUY_RESERVATION);
        assertThat(processed.getReservedQuantity()).isZero();
        verifyNoInteractions(positions);
    }

    @Test
    void approvesSellAndRecordsQuantityReservationWithoutLookingUpPrice() {
        var order = order(OrderSide.SELL, OrderType.MARKET);
        var processed = registerNewOrder(order);
        when(portfolios.existsByIdAndUserId(portfolioId, userId)).thenReturn(true);
        when(positions.tryReserveQuantity(portfolioId, ASSET, QUANTITY)).thenReturn(true);

        service.processCreatedOrder(order);

        assertApproved(order, processed);
        assertThat(processed.getReservedCash()).isZero();
        assertThat(processed.getReservedQuantity()).isEqualTo(QUANTITY);
        verifyNoInteractions(prices);
    }

    @Test
    void rejectsBuyWithoutUsablePriceBeforeReservingCash() {
        var order = order(OrderSide.BUY, OrderType.MARKET);
        var processed = registerNewOrder(order);
        when(portfolios.existsByIdAndUserId(portfolioId, userId)).thenReturn(true);
        when(prices.findUsablePrice(ASSET)).thenReturn(Optional.empty());

        service.processCreatedOrder(order);

        assertRejected(order, processed, OrderRejectionReason.UNKNOWN_MARKET_PRICE);
        verify(portfolios).existsByIdAndUserId(portfolioId, userId);
        verifyNoMoreInteractions(portfolios);
        verifyNoInteractions(positions);
    }

    @Test
    void rejectsBuyWhenCashReservationFails() {
        var order = order(OrderSide.BUY, OrderType.MARKET);
        var processed = registerNewOrder(order);
        when(portfolios.existsByIdAndUserId(portfolioId, userId)).thenReturn(true);
        when(prices.findUsablePrice(ASSET)).thenReturn(Optional.of(new BigDecimal("12.50")));
        when(portfolios.tryReserveCash(eq(portfolioId), argThat(amount -> amount.compareTo(BUY_RESERVATION) == 0)))
            .thenReturn(false);

        service.processCreatedOrder(order);

        assertRejected(order, processed, OrderRejectionReason.INSUFFICIENT_CASH);
    }

    @Test
    void rejectsSellWhenQuantityReservationFails() {
        var order = order(OrderSide.SELL, OrderType.MARKET);
        var processed = registerNewOrder(order);
        when(portfolios.existsByIdAndUserId(portfolioId, userId)).thenReturn(true);
        when(positions.tryReserveQuantity(portfolioId, ASSET, QUANTITY)).thenReturn(false);

        service.processCreatedOrder(order);

        assertRejected(order, processed, OrderRejectionReason.INSUFFICIENT_POSITION);
    }

    @ParameterizedTest
    @EnumSource(OrderSide.class)
    void rejectsOrderWhenPortfolioIsUnavailableToUser(OrderSide side) {
        var order = order(side, OrderType.MARKET);
        var processed = registerNewOrder(order);
        when(portfolios.existsByIdAndUserId(portfolioId, userId)).thenReturn(false);

        service.processCreatedOrder(order);

        assertRejected(order, processed, OrderRejectionReason.PORTFOLIO_NOT_FOUND);
        verify(portfolios).existsByIdAndUserId(portfolioId, userId);
        verifyNoMoreInteractions(portfolios);
        verifyNoInteractions(positions, prices);
    }

    @Test
    void rejectsUnsupportedOrderTypeBeforeReservingResources() {
        var order = order(OrderSide.BUY, OrderType.LIMIT);
        var processed = registerNewOrder(order);
        when(portfolios.existsByIdAndUserId(portfolioId, userId)).thenReturn(true);

        service.processCreatedOrder(order);

        assertRejected(order, processed, OrderRejectionReason.UNSUPPORTED_ORDER_TYPE);
        verify(portfolios).existsByIdAndUserId(portfolioId, userId);
        verifyNoMoreInteractions(portfolios);
        verifyNoInteractions(positions, prices);
    }

    @Test
    void skipsDuplicateOrderWithoutMakingAnotherReservationOrDecision() {
        var order = order(OrderSide.BUY, OrderType.MARKET);
        when(processedOrders.insertIfNotExists(order.id(), userId, portfolioId, QUANTITY, ASSET,
            order.side().name(), OrderType.MARKET.name()))
            .thenReturn(Optional.empty());
        var saved = processedOrder(order.id(), order.side(), OrderType.MARKET);
        when(processedOrders.findById(order.id())).thenReturn(Optional.of(saved));

        service.processCreatedOrder(order);

        verifyNoInteractions(portfolios, positions, prices, eventPublisher);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "12.00"})
    void settlesBuyAtExecutionPriceWithoutShortfallWhenBalanceIsNonNegative(String balance) {
        var trade = prepareBuySettlement(balance);

        service.applyTrade(trade);

        verifyBuySettlement();
        verifyNoInteractions(applicationEvents);
    }

    @Test
    void settlesBuyWithNegativeCashAndSignalsShortfall() {
        var trade = prepareBuySettlement("-1.75");

        service.applyTrade(trade);

        verifyBuySettlement();
        var signal = ArgumentCaptor.forClass(PortfolioCashShortfallDetectedEvent.class);
        verify(applicationEvents).publishEvent(signal.capture());
        assertThat(signal.getValue().tradeId()).isEqualTo(trade.tradeId());
        assertThat(signal.getValue().cashBalance()).isEqualByComparingTo("-1.75");
        assertThat(signal.getValue().shortfallAmount()).isEqualByComparingTo("1.75");
    }

    @Test
    void settlesSellAtExecutionPriceAndReleasesReservedUnits() {
        var trade = trade(OrderSide.SELL, QUANTITY);
        registerTradeWithApprovedOrder(trade);
        when(processedOrders.testAndSetExecuted(trade.orderId())).thenReturn(1);
        when(portfolios.tryAddCash(portfolioId, EXECUTION_TOTAL)).thenReturn(true);
        when(positions.tryReleaseReservedQuantity(portfolioId, ASSET, QUANTITY)).thenReturn(true);
        when(positions.tryWithdrawQuantity(portfolioId, ASSET, QUANTITY)).thenReturn(true);

        service.applyTrade(trade);

        verify(portfolios).tryAddCash(portfolioId, EXECUTION_TOTAL);
        verify(positions).tryReleaseReservedQuantity(portfolioId, ASSET, QUANTITY);
        verify(positions).tryWithdrawQuantity(portfolioId, ASSET, QUANTITY);
        verifyNoInteractions(prices, applicationEvents);
    }

    @ParameterizedTest
    @CsvSource({"BUY, 1", "BUY, 3", "SELL, 1", "SELL, 3"})
    void rejectsExecutionQuantityDifferentFromApprovedQuantity(OrderSide side, long quantity) {
        var trade = trade(side, BigInteger.valueOf(quantity));
        registerTradeWithApprovedOrder(trade);

        assertThatThrownBy(() -> service.applyTrade(trade)).isInstanceOf(InvalidTradeException.class);

        verifyNoInteractions(portfolios, positions, applicationEvents);
    }

    @Test
    void rejectsExecutionForRejectedOrder() {
        var trade = trade(OrderSide.SELL, QUANTITY);
        var order = registerTradeWithApprovedOrder(trade);
        order.setDecision(OrderDecision.REJECTED);
        order.setReservedQuantity(BigInteger.ZERO);

        assertThatThrownBy(() -> service.applyTrade(trade)).isInstanceOf(InvalidTradeException.class);

        verifyNoInteractions(portfolios, positions, applicationEvents);
    }

    @Test
    void rejectsDifferentTradeForAlreadyExecutedOrder() {
        var trade = trade(OrderSide.SELL, QUANTITY);
        var order = registerTradeWithApprovedOrder(trade);
        order.setExecuted(true);
        when(processedOrders.testAndSetExecuted(trade.orderId())).thenReturn(0);

        assertThatThrownBy(() -> service.applyTrade(trade)).isInstanceOf(TradeForExecutedOrderException.class);

        verifyNoInteractions(portfolios, positions, applicationEvents);
    }

    @Test
    void skipsAlreadyAppliedTradeWithoutSettlingAgain() {
        var trade = trade(OrderSide.BUY, QUANTITY);
        var order = processedOrder(trade.orderId(), trade.side(), OrderType.MARKET);
        order.setDecision(OrderDecision.APPROVED);
        order.setExecuted(true);
        when(processedOrders.findById(trade.orderId())).thenReturn(Optional.of(order));
        when(appliedTrades.insertIfNotExists(trade.tradeId(), trade.orderId())).thenReturn(Optional.empty());
        when(appliedTrades.findById(trade.tradeId())).thenReturn(Optional.of(appliedTrade));
        when(appliedTrade.getOrder()).thenReturn(order);

        service.applyTrade(trade);

        verify(processedOrders, never()).testAndSetExecuted(trade.orderId());
        verifyNoInteractions(portfolios, positions, prices, eventPublisher, applicationEvents);
    }

    private Trade prepareBuySettlement(String balance) {
        var trade = trade(OrderSide.BUY, QUANTITY);
        registerTradeWithApprovedOrder(trade);
        when(processedOrders.testAndSetExecuted(trade.orderId())).thenReturn(1);
        when(portfolios.tryReleaseCash(portfolioId, BUY_RESERVATION)).thenReturn(true);
        when(portfolios.withdrawCash(portfolioId, EXECUTION_TOTAL)).thenReturn(Optional.of(new BigDecimal(balance)));
        return trade;
    }

    private void verifyBuySettlement() {
        verify(portfolios).tryReleaseCash(portfolioId, BUY_RESERVATION);
        verify(portfolios).withdrawCash(portfolioId, EXECUTION_TOTAL);
        verify(positions).addQuantity(portfolioId, ASSET, QUANTITY);
        verifyNoInteractions(prices);
    }

    private Order order(OrderSide side, OrderType type) {
        return new Order(UUID.randomUUID(), userId, portfolioId, QUANTITY, ASSET, side, type,
            OrderState.PENDING_APPROVAL);
    }

    private Trade trade(OrderSide side, BigInteger executionQuantity) {
        return new Trade(UUID.randomUUID(), UUID.randomUUID(), userId, portfolioId, ASSET, side,
            QUANTITY, executionQuantity, new BigDecimal("14.00"));
    }

    private ProcessedOrder registerNewOrder(Order order) {
        var processed = processedOrder(order.id(), order.side(), order.type());
        when(processedOrders.insertIfNotExists(order.id(), userId, portfolioId, QUANTITY, ASSET,
            order.side().name(), order.type().name()))
            .thenReturn(Optional.of(processed));
        return processed;
    }

    private ProcessedOrder registerTradeWithApprovedOrder(Trade trade) {
        var processed = processedOrder(trade.orderId(), trade.side(), OrderType.MARKET);
        processed.setDecision(OrderDecision.APPROVED);
        if (trade.side() == OrderSide.BUY) {
            processed.setReservedCash(BUY_RESERVATION);
        } else {
            processed.setReservedQuantity(QUANTITY);
        }
        when(processedOrders.findById(trade.orderId())).thenReturn(Optional.of(processed));
        when(appliedTrades.insertIfNotExists(trade.tradeId(), trade.orderId())).thenReturn(Optional.of(appliedTrade));
        return processed;
    }

    private ProcessedOrder processedOrder(UUID orderId, OrderSide side, OrderType type) {
        var portfolio = new Portfolio(userId, "Trading", new BigDecimal("100.00"));
        ReflectionTestUtils.setField(portfolio, "id", portfolioId);
        return new ProcessedOrder(orderId, userId, portfolio, QUANTITY, ASSET, side, type,
            BigDecimal.ZERO, BigInteger.ZERO, false, null, List.of(), null, null);
    }

    private void assertApproved(Order order, ProcessedOrder processed) {
        assertThat(processed.getDecision()).isEqualTo(OrderDecision.APPROVED);
        assertThat(publishedDecision()).isInstanceOfSatisfying(OrderApprovedEvent.class,
            approved -> assertThat(approved.order()).isEqualTo(order));
    }

    private void assertRejected(Order order, ProcessedOrder processed, OrderRejectionReason reason) {
        assertThat(processed.getDecision()).isEqualTo(OrderDecision.REJECTED);
        assertThat(processed.getReservedCash()).isZero();
        assertThat(processed.getReservedQuantity()).isZero();
        assertThat(publishedDecision()).isInstanceOfSatisfying(OrderRejectedEvent.class, rejected -> {
            assertThat(rejected.orderId()).isEqualTo(order.id());
            assertThat(rejected.rejectionReason()).isEqualTo(reason);
        });
    }

    private Event publishedDecision() {
        var event = ArgumentCaptor.forClass(Event.class);
        verify(eventPublisher).publish(event.capture());
        return event.getValue();
    }
}
