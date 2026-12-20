package ivan.tradebrim.portfolio.messaging.publisher;

import ivan.tradebrim.portfolio.messaging.event.Event;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class KafkaEventPublisher implements EventPublisher {
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Override
    public void publish(String topic, Event event) {
        kafkaTemplate.send(topic, event);
    }
}
