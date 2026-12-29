package com.tradebrim.order.messaging.publisher;

import com.tradebrim.order.domain.Outbox;
import com.tradebrim.order.messaging.event.Event;
import com.tradebrim.order.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class OutboxEventPublisher implements EventPublisher {

    private final OutboxRepository repository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(Event event) {

        Outbox outboxEvent = new Outbox(
            event.eventId(),
            event.topic(),
            event.key(),
            event.type(),
            objectMapper.valueToTree(event)
        );

        repository.save(outboxEvent);
    }
}