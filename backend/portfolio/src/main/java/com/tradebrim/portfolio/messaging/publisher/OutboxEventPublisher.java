package com.tradebrim.portfolio.messaging.publisher;

import com.tradebrim.portfolio.domain.Outbox;
import com.tradebrim.portfolio.messaging.event.Event;
import com.tradebrim.portfolio.repository.OutboxRepository;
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