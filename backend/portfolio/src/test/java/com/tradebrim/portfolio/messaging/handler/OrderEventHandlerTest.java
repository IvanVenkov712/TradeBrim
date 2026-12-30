package com.tradebrim.portfolio.messaging.handler;

import com.tradebrim.portfolio.enums.OrderRejectionReason;
import com.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import com.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import com.tradebrim.portfolio.messaging.event.OrderExecutedEvent;
import com.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import com.tradebrim.portfolio.service.OrderEventProcessingService;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.listener.adapter.DelegatingInvocableHandler;
import org.springframework.messaging.handler.annotation.support.DefaultMessageHandlerMethodFactory;
import org.springframework.messaging.support.GenericMessage;

import java.util.Arrays;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class OrderEventHandlerTest {
    @Test
    void ignoresUnmatchedEventsAndDispatchesCreatedAndExecutedOrders() throws Exception {
        var processingService = mock(OrderEventProcessingService.class);
        var listener = new OrderEventHandler(processingService);
        var methodFactory = new DefaultMessageHandlerMethodFactory();
        methodFactory.afterPropertiesSet();
        var handlerMethods = Arrays.stream(OrderEventHandler.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(KafkaHandler.class))
            .toList();
        var defaultMethod = handlerMethods.stream()
            .filter(method -> method.getAnnotation(KafkaHandler.class).isDefault())
            .findFirst()
            .orElseThrow();
        var handlers = handlerMethods.stream()
            .map(method -> methodFactory.createInvocableHandlerMethod(listener, method))
            .toList();
        var defaultHandler = methodFactory.createInvocableHandlerMethod(listener, defaultMethod);
        var dispatcher = new DelegatingInvocableHandler(handlers, defaultHandler, listener, null, null, null, null);

        dispatcher.invoke(new GenericMessage<>(new OrderApprovedEvent(UUID.randomUUID(), null)));
        dispatcher.invoke(new GenericMessage<>(new OrderRejectedEvent(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OrderRejectionReason.INSUFFICIENT_CASH
        )));
        dispatcher.invoke(new GenericMessage<>("unmatched payload"));

        verifyNoInteractions(processingService);

        var created = new OrderCreatedEvent(UUID.randomUUID(), null);
        var executed = new OrderExecutedEvent(UUID.randomUUID(), null);
        dispatcher.invoke(new GenericMessage<>(created));
        dispatcher.invoke(new GenericMessage<>(executed));

        verify(processingService).processOrderCreatedEvent(created);
        verify(processingService).processOrderExecutedEvent(executed);
    }
}
