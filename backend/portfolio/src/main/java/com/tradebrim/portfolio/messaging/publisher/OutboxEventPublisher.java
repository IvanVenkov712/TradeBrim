package com.tradebrim.portfolio.messaging.publisher;

import com.tradebrim.portfolio.exception.EventPublishException;
import com.tradebrim.portfolio.messaging.event.Event;
import com.tradebrim.portfolio.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class OutboxEventPublisher implements EventPublisher {

    private final OutboxRepository outboxRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(Event event) {
        try {
            int rows = outboxRepository.saveFromEvent(
                event.eventId(),
                event.topic(),
                event.key(),
                event.type(),
                event
            );
            if (rows == 0) {
                throw new EventPublishException("There were no affected rows");
            }
        } catch (Exception e) {
            throw new EventPublishException("Event was not published", e);
        }


    }
}
