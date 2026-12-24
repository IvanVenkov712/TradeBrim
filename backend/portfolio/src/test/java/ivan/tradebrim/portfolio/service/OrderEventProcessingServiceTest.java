package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.dto.Order;
import ivan.tradebrim.portfolio.dto.Trade;
import ivan.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderExecutedEvent;
import ivan.tradebrim.portfolio.repository.ProcessedEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderEventProcessingServiceTest {
    @Mock
    private ProcessedEventRepository processedEvents;
    @Mock
    private OrderProcessingService orderProcessing;

    private OrderEventProcessingService service;

    @BeforeEach
    void setUp() {
        service = new OrderEventProcessingService(new IdempotencyService(processedEvents), orderProcessing);
    }

    @Test
    void processesOrderOnlyOnceWhenCreatedEventIsRepeated() {
        var order = mock(Order.class);
        var event = new OrderCreatedEvent(UUID.randomUUID(), order);
        when(processedEvents.insertIfNotExists(event.eventId())).thenReturn(1, 0);

        service.processOrderCreatedEvent(event);
        verify(orderProcessing).processCreatedOrder(order);

        service.processOrderCreatedEvent(event);

        verifyNoMoreInteractions(orderProcessing);
    }

    @Test
    void appliesTradeOnlyOnceWhenExecutedEventIsRepeated() {
        var trade = mock(Trade.class);
        var event = new OrderExecutedEvent(UUID.randomUUID(), trade);
        when(processedEvents.insertIfNotExists(event.eventId())).thenReturn(1, 0);

        service.processOrderExecutedEvent(event);
        verify(orderProcessing).applyTrade(trade);

        service.processOrderExecutedEvent(event);

        verifyNoMoreInteractions(orderProcessing);
    }
}
