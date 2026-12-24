package com.tradebrim.portfolio.messaging.publisher;

import com.tradebrim.portfolio.messaging.event.Event;

public interface EventPublisher {
    void publish(Event event);
}
