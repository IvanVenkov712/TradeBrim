package com.tradebrim.order.messaging.publisher;

import com.tradebrim.order.messaging.event.Event;

public interface EventPublisher {
    void publish(Event event);
}
