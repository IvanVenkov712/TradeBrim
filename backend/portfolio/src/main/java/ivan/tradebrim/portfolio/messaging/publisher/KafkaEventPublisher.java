package ivan.tradebrim.portfolio.messaging.publisher;

import ivan.tradebrim.portfolio.messaging.event.Event;
import ivan.tradebrim.portfolio.messaging.event.PortfolioCashShortfallDetectedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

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

    /**
     * Logs the cash shortfall and attempts Kafka delivery after the settlement commits.
     *
     * @param event the shortfall reported during BUY settlement
     */
    @TransactionalEventListener
    public void publishCashShortfall(PortfolioCashShortfallDetectedEvent event) {
        log.atWarn()
            .addKeyValue("portfolioId", event.portfolioId())
            .addKeyValue("orderId", event.orderId())
            .addKeyValue("tradeId", event.tradeId())
            .addKeyValue("cashBalance", event.cashBalance())
            .addKeyValue("shortfallAmount", event.shortfallAmount())
            .log("BUY settlement left a cash shortfall");

        try {
            kafkaTemplate.send(event.topic(), event.portfolioId().toString(), event)
                .whenComplete((result, failure) -> {
                    if (failure != null) {
                        logCashShortfallPublishFailure(event, failure);
                    }
                });
        } catch (RuntimeException failure) {
            logCashShortfallPublishFailure(event, failure);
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

    private void logCashShortfallPublishFailure(PortfolioCashShortfallDetectedEvent event, Throwable failure) {
        log.error("Failed to publish cash shortfall event {} for trade {}", event.eventId(), event.tradeId(), failure);
    }
}
