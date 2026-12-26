package com.tradebrim.order.service;

import com.tradebrim.order.messaging.event.OrderApprovedEvent;
import com.tradebrim.order.messaging.event.OrderExecutedEvent;
import com.tradebrim.order.messaging.event.OrderRejectedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderEventService {
    private final IdempotencyService idempotencyService;
    private final OrderService orderService;

    @Transactional
    public void processOrderApprovedEvent(OrderApprovedEvent event) {
        if (idempotencyService.registerEvent(event)) {
            orderService.approveOrder(event.order());
        }
    }

    @Transactional
    public void processOrderRejectedEvent(OrderRejectedEvent event) {
        if (idempotencyService.registerEvent(event)) {
            orderService.rejectOrder(event.orderId(), event.rejectionReason());
        }
    }

    @Transactional
    public void processOrderExecutedEvent(OrderExecutedEvent event) {
        if (idempotencyService.registerEvent(event)) {
            orderService.executeOrder(event.trade());
        }
    }
}
