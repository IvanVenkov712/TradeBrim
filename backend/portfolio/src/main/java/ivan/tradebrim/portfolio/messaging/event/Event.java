package ivan.tradebrim.portfolio.messaging.event;

import java.util.UUID;

public interface Event {
    UUID eventId();

    String topic();

    String key();
}
