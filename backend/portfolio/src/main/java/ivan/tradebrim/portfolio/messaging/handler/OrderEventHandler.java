package ivan.tradebrim.portfolio.messaging.handler;

import ivan.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import ivan.tradebrim.portfolio.service.IdempotencyService;
import ivan.tradebrim.portfolio.service.OrderProcessingService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.KafkaListeners;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@KafkaListener(
    topics = "orders",
    groupId = "portfolio-service"
)
public class OrderEventHandler {
    private final OrderProcessingService orderProcessingService;
    private final IdempotencyService idempotencyService;

    @KafkaHandler
    public void handleOrderCreatedEvent(OrderCreatedEvent event) {
        if (idempotencyService.registerEvent(event)) {
            orderProcessingService.processCreatedOrder(event.order());
        }
    }

    @KafkaHandler
    public void handleOrderExecutedEvent(OrderCreatedEvent event) {
        if (idempotencyService.registerEvent(event)) {
            orderProcessingService.processCreatedOrder(event.order());
        }
    }
}
