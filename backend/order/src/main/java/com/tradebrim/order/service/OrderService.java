package com.tradebrim.order.service;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.dto.CreateOrderRequest;
import com.tradebrim.order.dto.OrderDto;
import com.tradebrim.order.dto.OrderFilter;
import com.tradebrim.order.dto.OrderResponse;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.exception.IdempotencyConflictException;
import com.tradebrim.order.exception.OrderNotFoundException;
import com.tradebrim.order.messaging.event.OrderCreatedEvent;
import com.tradebrim.order.messaging.publisher.EventPublisher;
import com.tradebrim.order.repository.OrderRepository;
import com.tradebrim.order.repository.specification.OrderSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderService {
    private final OrderRepository orderRepository;
    private final EventPublisher eventPublisher;

    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request, UUID idempotencyKey) {
        Order order = request.toOrder();
        order.setIdempotencyKey(idempotencyKey);

        if (insertIfAbsent(request, idempotencyKey)) {
            eventPublisher.publish(
                new OrderCreatedEvent(UUID.randomUUID(), OrderDto.of(order))
            );
            return OrderResponse.of(order);
        }

        Order existing = orderRepository
            .findByUserIdAndIdempotencyKey(request.userId(), idempotencyKey)
            .orElseThrow();

        if (!matchesRequest(existing, request)) {
            throw new IdempotencyConflictException("Conflicting orders for the same operation");
        }
        return OrderResponse.of(existing);
    }

    @Transactional
    boolean insertIfAbsent(CreateOrderRequest request, UUID idempotencyKey) {
        return orderRepository.insertIfAbsent(
            request.userId(),
            request.portfolioId(),
            request.quantity(),
            request.asset(),
            request.side(),
            request.type(),
            idempotencyKey
        ) > 0;
    }

    private boolean matchesRequest(
        Order order,
        CreateOrderRequest request
    ) {
        return order.getUserId().equals(request.userId())
            && order.getPortfolioId().equals(request.portfolioId())
            && order.getQuantity().equals(request.quantity())
            && order.getAsset().equals(request.asset())
            && order.getSide() == request.side()
            && order.getType() == request.type();
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> search(OrderFilter filter, Pageable pageable) {

        return orderRepository.findAll(OrderSpecifications.filter(filter), pageable)
            .map(OrderResponse::of);
    }

    @Transactional(readOnly = true)
    public OrderResponse getById(UUID userId, UUID orderId) {
        Order order = orderRepository.findById(orderId).orElseThrow(
            () -> new OrderNotFoundException("Order was not found")
        );
        if (!order.getUserId().equals(userId)) {
            throw new OrderNotFoundException("Order was not found");
        }
        return OrderResponse.of(order);
    }

    void transitionState(UUID orderId, OrderState expectedState, OrderState newState) {
        int rows = orderRepository.transitionState(
            orderId, expectedState, newState
        );
        if (rows == 0) {
            if (!orderRepository.existsById(orderId)) {
                throw new OrderNotFoundException("Order was not found");
            }
            throw new IllegalStateException("The order wasn't in the expected state");
        }
    }

    @Transactional
    public void approveOrder(UUID orderId) {
        transitionState(orderId, OrderState.PENDING_APPROVAL, OrderState.PENDING_EXECUTION);
    }

    @Transactional
    public void rejectOrder(UUID orderId) {
        transitionState(orderId, OrderState.PENDING_APPROVAL, OrderState.REJECTED);
    }

    @Transactional
    public void executeOrder(UUID orderId) {
        transitionState(orderId, OrderState.PENDING_EXECUTION, OrderState.EXECUTED);
    }
}
