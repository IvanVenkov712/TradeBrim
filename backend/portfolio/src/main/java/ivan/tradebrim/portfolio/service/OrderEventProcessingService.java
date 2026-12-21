package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderExecutedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderEventProcessingService {
    private final IdempotencyService idempotencyService;
    private final OrderProcessingService orderProcessingService;

    @Transactional
    public void processOrderCreatedEvent(OrderCreatedEvent event) {
        if (idempotencyService.registerEvent(event)) {
            orderProcessingService.processCreatedOrder(event.order());
        }
    }

    @Transactional
    public void processOrderExecutedEvent(OrderExecutedEvent event) {
        if (idempotencyService.registerEvent(event)) {
            orderProcessingService.applyTrade(event.trade());
        }
    }
}
