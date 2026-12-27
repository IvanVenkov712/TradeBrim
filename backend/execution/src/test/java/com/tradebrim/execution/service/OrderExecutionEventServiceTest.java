package com.tradebrim.execution.service;

import com.tradebrim.execution.dto.Order;
import com.tradebrim.execution.enums.OrderSide;
import com.tradebrim.execution.enums.OrderState;
import com.tradebrim.execution.enums.OrderType;
import com.tradebrim.execution.exception.PriceNotFoundException;
import com.tradebrim.execution.messaging.event.OrderApprovedEvent;
import com.tradebrim.execution.repository.ProcessedEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigInteger;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderExecutionEventServiceTest {
    @Mock
    private ProcessedEventRepository processedEventRepository;
    @Mock
    private OrderExecutionService orderExecutionService;
    private OrderExecutionEventService service;

    @BeforeEach
    void setUp() {
        service = new OrderExecutionEventService(
            new IdempotencyService(processedEventRepository), orderExecutionService
        );
    }

    @Test
    void redeliveredEventExecutesOnlyOnFirstRegistration() {
        OrderApprovedEvent event = approval();
        when(processedEventRepository.insertIfNotExists(event.eventId())).thenReturn(1, 0);

        service.processOrderApprovedEvent(event);
        service.processOrderApprovedEvent(event);

        var calls = inOrder(processedEventRepository, orderExecutionService);
        calls.verify(processedEventRepository).insertIfNotExists(event.eventId());
        calls.verify(orderExecutionService).executeOrder(event.order());
        calls.verify(processedEventRepository).insertIfNotExists(event.eventId());
        verifyNoMoreInteractions(orderExecutionService, processedEventRepository);
    }

    @Test
    void distinctEventIdsForSameOrderBothReachOrderExecution() {
        OrderApprovedEvent first = approval();
        OrderApprovedEvent second = new OrderApprovedEvent(UUID.randomUUID(), first.order());
        when(processedEventRepository.insertIfNotExists(first.eventId())).thenReturn(1);
        when(processedEventRepository.insertIfNotExists(second.eventId())).thenReturn(1);

        service.processOrderApprovedEvent(first);
        service.processOrderApprovedEvent(second);

        var calls = inOrder(processedEventRepository, orderExecutionService);
        calls.verify(processedEventRepository).insertIfNotExists(first.eventId());
        calls.verify(orderExecutionService).executeOrder(first.order());
        calls.verify(processedEventRepository).insertIfNotExists(second.eventId());
        calls.verify(orderExecutionService).executeOrder(second.order());
        verifyNoMoreInteractions(orderExecutionService, processedEventRepository);
    }

    @Test
    void propagatesExecutionFailureToCaller() {
        OrderApprovedEvent event = approval();
        var failure = new PriceNotFoundException("No price for ACME");
        when(processedEventRepository.insertIfNotExists(event.eventId())).thenReturn(1);
        doThrow(failure).when(orderExecutionService).executeOrder(event.order());

        assertThatThrownBy(() -> service.processOrderApprovedEvent(event)).isSameAs(failure);
    }

    private static OrderApprovedEvent approval() {
        Order order = new Order(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), BigInteger.valueOf(7),
            "ACME", OrderSide.BUY, OrderType.MARKET, OrderState.PENDING_EXECUTION
        );
        return new OrderApprovedEvent(UUID.randomUUID(), order);
    }
}
