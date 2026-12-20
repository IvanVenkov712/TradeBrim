package ivan.tradebrim.portfolio.messaging.event;

public interface OrderEvent extends Event {
    default String topic() {
        return "orders";
    }
}
