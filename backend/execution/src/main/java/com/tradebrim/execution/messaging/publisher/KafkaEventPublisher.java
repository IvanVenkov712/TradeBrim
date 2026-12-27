package com.tradebrim.execution.messaging.publisher;

import com.tradebrim.execution.messaging.event.Event;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class KafkaEventPublisher implements EventPublisher {
    private final KafkaTemplate<String, Object> kafkaTemplate;

    /**
     * Submits an asynchronous Kafka send using the event's topic and key. Immediate failures
     * propagate to the caller. Failures reported by the send future are logged.
     *
     * @param event the event to send
     */
    @Override
    public void publish(Event event) {
        try {
            kafkaTemplate.send(event.topic(), event.key(), event)
                .whenComplete((result, failure) -> {
                        if (failure == null) {
                            logSuccessfulEventPublish(event);
                        } else {
                            logUnsuccessfulEventPublish(event, failure);
                        }
                    }
                );
        } catch (RuntimeException e) {
            logUnsuccessfulEventPublish(event, e);
            throw e;
        }
    }


    private void logUnsuccessfulEventPublish(Event event, Throwable failure) {
        log.error(
            "Failed to publish event {}.", event, failure
        );
    }

    private void logSuccessfulEventPublish(Event event) {
        log.info(
            "Published event {}", event
        );
    }
}
