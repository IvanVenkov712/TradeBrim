package com.tradebrim.execution.service;

import com.tradebrim.execution.messaging.event.OrderApprovedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderExecutionEventService {
    private final IdempotencyService idempotencyService;
    private final OrderExecutionService orderExecutionService;

    @Transactional
    public void processOrderApprovedEvent(OrderApprovedEvent event) {
        if (idempotencyService.registerEvent(event)) {
            orderExecutionService.executeOrder(event.order());
        }
    }
}
