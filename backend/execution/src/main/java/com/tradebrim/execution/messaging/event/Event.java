package com.tradebrim.execution.messaging.event;

import java.util.UUID;

/**
 * An event with a persistent identity and Kafka routing information.
 */
public interface Event {
    /** @return the event ID used to detect redelivery */
    UUID eventId();

    /** @return the destination Kafka topic */
    String topic();

    /** @return the Kafka record key */
    String key();

    String type();
}
