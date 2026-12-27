package com.tradebrim.order.service;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.domain.OrderExecution;
import com.tradebrim.order.dto.OrderDto;
import com.tradebrim.order.dto.Trade;
import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.enums.OrderType;
import com.tradebrim.order.exception.IdempotencyConflictException;
import com.tradebrim.order.exception.InvalidStateTransitionException;
import com.tradebrim.order.exception.OrderMismatchException;
import com.tradebrim.order.messaging.publisher.EventPublisher;
import com.tradebrim.order.repository.OrderExecutionRepository;
import com.tradebrim.order.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Optional;
import java.util.UUID;

import static com.tradebrim.order.enums.OrderRejectionReason.INSUFFICIENT_CASH;
import static com.tradebrim.order.enums.OrderState.EXECUTED;
import static com.tradebrim.order.enums.OrderState.PENDING_APPROVAL;
import static com.tradebrim.order.enums.OrderState.PENDING_EXECUTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {
    @Mock
    private OrderRepository orders;
    @Mock
    private OrderExecutionRepository executions;
    @Mock
    private EventPublisher publisher;

    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(orders, executions, publisher);
    }

    @Test
    void delegatesApprovalToMatchingOrder() {
        var order = spy(orderWithId(PENDING_APPROVAL));
        var approval = OrderDto.of(order);
        when(orders.findByIdForUpdate(approval.id())).thenReturn(Optional.of(order));
        doNothing().when(order).approve();

        service.approveOrder(approval);

        verify(order).approve();
    }

    @Test
    void detectsChangedOrderDataBeforeDelegatingApproval() {
        var order = spy(orderWithId(PENDING_EXECUTION));
        var changedOrder = new OrderDto(order.getId(), order.getUserId(), order.getPortfolioId(),
            BigInteger.TWO, order.getAsset(), order.getSide(), order.getType(), PENDING_APPROVAL);
        when(orders.findByIdForUpdate(changedOrder.id())).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.approveOrder(changedOrder))
            .isInstanceOf(OrderMismatchException.class);
        verify(order, never()).approve();
    }

    @Test
    void delegatesRejectionWithReceivedReason() {
        var orderId = UUID.randomUUID();
        var order = mock(Order.class);
        when(orders.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));

        service.rejectOrder(orderId, INSUFFICIENT_CASH);

        verify(order).reject(INSUFFICIENT_CASH);
    }

    @Test
    void recordsFullExecutionAndTransitionsApprovedOrder() {
        var order = storedOrder(PENDING_EXECUTION);
        var trade = tradeFor(order, UUID.randomUUID(), new BigDecimal("12.50"));
        when(executions.insertIfAbsent(trade.tradeId(), order.getId(), trade.executionPrice(),
            trade.executionQuantity())).thenReturn(1);

        service.executeOrder(trade);

        verify(executions).insertIfAbsent(trade.tradeId(), order.getId(), trade.executionPrice(),
            trade.executionQuantity());
        assertThat(order.getState()).isEqualTo(EXECUTED);
    }

    @ParameterizedTest
    @EnumSource(value = OrderState.class, names = {"PENDING_APPROVAL", "REJECTED"})
    void cannotExecuteOrderBeforeApprovalOrAfterRejection(OrderState state) {
        var order = storedOrder(state);
        var trade = tradeFor(order, UUID.randomUUID(), new BigDecimal("12.50"));

        assertThatThrownBy(() -> service.executeOrder(trade))
            .isInstanceOf(InvalidStateTransitionException.class);
        assertThat(order.getState()).isEqualTo(state);
        verifyNoInteractions(executions);
    }

    @Test
    void acceptsRepeatedExecutionWithEquivalentPrice() {
        var order = storedOrder(EXECUTED);
        var trade = tradeFor(order, UUID.randomUUID(), new BigDecimal("12.500"));
        var recordedExecution = new OrderExecution(trade.tradeId(), order, new BigDecimal("12.50"),
            trade.executionQuantity());
        when(executions.findById(trade.tradeId())).thenReturn(Optional.of(recordedExecution));

        service.executeOrder(trade);

        verify(executions).findById(trade.tradeId());
        verifyNoMoreInteractions(executions);
        assertThat(order.getState()).isEqualTo(EXECUTED);
    }

    @Test
    void detectsDifferentTradeIdForExecutedOrder() {
        var order = storedOrder(EXECUTED);
        var trade = tradeFor(order, UUID.randomUUID(), new BigDecimal("12.50"));
        when(executions.findById(trade.tradeId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.executeOrder(trade))
            .isInstanceOf(IdempotencyConflictException.class);
        verify(executions).findById(trade.tradeId());
        verifyNoMoreInteractions(executions);
        assertThat(order.getState()).isEqualTo(EXECUTED);
    }

    @Test
    void detectsChangedExecutionPriceForRecordedTrade() {
        var order = storedOrder(EXECUTED);
        var trade = tradeFor(order, UUID.randomUUID(), new BigDecimal("12.51"));
        var recordedExecution = new OrderExecution(trade.tradeId(), order, new BigDecimal("12.50"),
            trade.executionQuantity());
        when(executions.findById(trade.tradeId())).thenReturn(Optional.of(recordedExecution));

        assertThatThrownBy(() -> service.executeOrder(trade))
            .isInstanceOf(IdempotencyConflictException.class);
        verify(executions).findById(trade.tradeId());
        verifyNoMoreInteractions(executions);
        assertThat(order.getState()).isEqualTo(EXECUTED);
    }

    @Test
    void detectsTradeIdAlreadyRecordedForDifferentOrder() {
        var order = storedOrder(PENDING_EXECUTION);
        var otherOrder = orderWithId(EXECUTED);
        var trade = tradeFor(order, UUID.randomUUID(), new BigDecimal("12.50"));
        var recordedExecution = new OrderExecution(trade.tradeId(), otherOrder, trade.executionPrice(),
            trade.executionQuantity());
        when(executions.insertIfAbsent(trade.tradeId(), order.getId(), trade.executionPrice(),
            trade.executionQuantity())).thenReturn(0);
        when(executions.findById(trade.tradeId())).thenReturn(Optional.of(recordedExecution));

        assertThatThrownBy(() -> service.executeOrder(trade))
            .isInstanceOf(IdempotencyConflictException.class);
        assertThat(order.getState()).isEqualTo(PENDING_EXECUTION);
    }

    private Order storedOrder(OrderState state) {
        var order = orderWithId(state);
        when(orders.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        return order;
    }

    private Order orderWithId(OrderState state) {
        var order = new Order(UUID.randomUUID(), UUID.randomUUID(), BigInteger.ONE,
            "AAPL", OrderSide.BUY, OrderType.MARKET, state);
        ReflectionTestUtils.setField(order, "id", UUID.randomUUID());
        return order;
    }

    private Trade tradeFor(Order order, UUID tradeId, BigDecimal price) {
        return new Trade(tradeId, order.getId(), order.getUserId(), order.getPortfolioId(),
            order.getAsset(), order.getSide(), order.getQuantity(), order.getQuantity(), price);
    }
}
