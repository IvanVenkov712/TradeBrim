package com.tradebrim.execution.messaging.publisher;

import com.tradebrim.execution.domain.Outbox;
import com.tradebrim.execution.messaging.event.Event;
import com.tradebrim.execution.repository.OutboxRepository;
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