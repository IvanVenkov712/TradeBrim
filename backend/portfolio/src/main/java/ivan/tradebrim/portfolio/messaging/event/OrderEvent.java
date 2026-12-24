package ivan.tradebrim.portfolio.messaging.event;

/**
 * An event on the shared {@code orders} topic, keyed by order ID.
 */
public interface OrderEvent extends Event {
    default String topic() {
        return "orders";
    }
}
