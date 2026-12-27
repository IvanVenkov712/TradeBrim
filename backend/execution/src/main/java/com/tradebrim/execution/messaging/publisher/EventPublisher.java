package com.tradebrim.execution.messaging.publisher;

import com.tradebrim.execution.messaging.event.Event;

public interface EventPublisher {
    void publish(Event event);
}
