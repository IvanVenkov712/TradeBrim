package ivan.tradebrim.portfolio.events;

import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

public abstract class Event {
    @Getter
    private final UUID id;

    public Event() {
        this.id = UUID.randomUUID();
    }
}
