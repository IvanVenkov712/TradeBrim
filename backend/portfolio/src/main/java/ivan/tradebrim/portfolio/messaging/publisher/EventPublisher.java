package ivan.tradebrim.portfolio.messaging.publisher;

import ivan.tradebrim.portfolio.messaging.event.Event;

public interface EventPublisher {
    void publish(String topic, Event event);
}
