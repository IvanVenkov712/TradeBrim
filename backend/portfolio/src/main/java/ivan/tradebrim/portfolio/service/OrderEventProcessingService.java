package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderExecutedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registers incoming order event IDs in the same database transaction as their processing.
 * A rollback also removes the event registration, allowing redelivery to retry the operation.
 */
@Service
@RequiredArgsConstructor
public class OrderEventProcessingService {
    private final IdempotencyService idempotencyService;
    private final OrderProcessingService orderProcessingService;

    /**
     * Processes the approval decision for a newly registered event ID.
     *
     * @param event the order creation event
     */
    @Transactional
    public void processOrderCreatedEvent(OrderCreatedEvent event) {
        if (idempotencyService.registerEvent(event)) {
            orderProcessingService.processCreatedOrder(event.order());
        }
    }

    /**
     * Applies the reported fill for a newly registered event ID.
     *
     * @param event the order execution event
     */
    @Transactional
    public void processOrderExecutedEvent(OrderExecutedEvent event) {
        if (idempotencyService.registerEvent(event)) {
            orderProcessingService.applyTrade(event.trade());
        }
    }
}
