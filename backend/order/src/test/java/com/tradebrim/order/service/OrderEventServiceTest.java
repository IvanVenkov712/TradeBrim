package com.tradebrim.order.service;

import com.tradebrim.order.dto.OrderDto;
import com.tradebrim.order.dto.Trade;
import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.enums.OrderType;
import com.tradebrim.order.messaging.event.OrderApprovedEvent;
import com.tradebrim.order.messaging.event.OrderExecutedEvent;
import com.tradebrim.order.messaging.event.OrderRejectedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;

import static com.tradebrim.order.enums.OrderRejectionReason.INSUFFICIENT_CASH;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderEventServiceTest {
    @Mock
    private IdempotencyService idempotency;
    @Mock
    private OrderService orders;

    private OrderEventService service;

    @BeforeEach
    void setUp() {
        service = new OrderEventService(idempotency, orders);
    }

    @Test
    void delegatesApprovalOnlyWhenEventIsRegistered() {
        var order = new OrderDto(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
            BigInteger.ONE, "AAPL", OrderSide.BUY, OrderType.MARKET, OrderState.PENDING_APPROVAL);
        var event = new OrderApprovedEvent(UUID.randomUUID(), order);
        when(idempotency.registerEvent(event)).thenReturn(true, false);

        service.processOrderApprovedEvent(event);
        service.processOrderApprovedEvent(event);

        var calls = inOrder(idempotency, orders);
        calls.verify(idempotency).registerEvent(event);
        calls.verify(orders).approveOrder(order);
        calls.verify(idempotency).registerEvent(event);
        verifyNoMoreInteractions(idempotency, orders);
    }

    @Test
    void delegatesRejectionOnlyWhenEventIsRegistered() {
        var event = new OrderRejectedEvent(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), INSUFFICIENT_CASH);
        when(idempotency.registerEvent(event)).thenReturn(true, false);

        service.processOrderRejectedEvent(event);
        service.processOrderRejectedEvent(event);

        var calls = inOrder(idempotency, orders);
        calls.verify(idempotency).registerEvent(event);
        calls.verify(orders).rejectOrder(event.orderId(), INSUFFICIENT_CASH);
        calls.verify(idempotency).registerEvent(event);
        verifyNoMoreInteractions(idempotency, orders);
    }

    @Test
    void delegatesExecutionOnlyWhenEventIsRegistered() {
        var trade = new Trade(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
            "AAPL", OrderSide.BUY, BigInteger.ONE, BigInteger.ONE, new BigDecimal("12.50"));
        var event = new OrderExecutedEvent(UUID.randomUUID(), trade);
        when(idempotency.registerEvent(event)).thenReturn(true, false);

        service.processOrderExecutedEvent(event);
        service.processOrderExecutedEvent(event);

        var calls = inOrder(idempotency, orders);
        calls.verify(idempotency).registerEvent(event);
        calls.verify(orders).executeOrder(trade);
        calls.verify(idempotency).registerEvent(event);
        verifyNoMoreInteractions(idempotency, orders);
    }
}
