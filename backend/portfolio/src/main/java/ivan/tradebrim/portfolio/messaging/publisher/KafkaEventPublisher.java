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

    @Override
    public void publish(Event event) {
        kafkaTemplate.send(event.topic(), event.key(), event);
    }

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

    private void logCashShortfallPublishFailure(PortfolioCashShortfallDetectedEvent event, Throwable failure) {
        log.error("Failed to publish cash shortfall event {} for trade {}", event.eventId(), event.tradeId(), failure);
    }
}
