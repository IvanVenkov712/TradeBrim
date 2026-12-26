package com.tradebrim.order.service;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.domain.OrderExecution;
import com.tradebrim.order.dto.CreateOrderRequest;
import com.tradebrim.order.dto.OrderDto;
import com.tradebrim.order.dto.OrderFilter;
import com.tradebrim.order.dto.OrderResponse;
import com.tradebrim.order.dto.Trade;
import com.tradebrim.order.enums.OrderRejectionReason;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.exception.IdempotencyConflictException;
import com.tradebrim.order.exception.InvalidStateTransitionException;
import com.tradebrim.order.exception.OrderMismatchException;
import com.tradebrim.order.exception.OrderNotFoundException;
import com.tradebrim.order.messaging.event.OrderCreatedEvent;
import com.tradebrim.order.messaging.publisher.EventPublisher;
import com.tradebrim.order.repository.OrderExecutionRepository;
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
    private final OrderExecutionRepository orderExecutionRepository;
    private final EventPublisher eventPublisher;

    @Transactional
    public OrderResponse createOrder(
        UUID userId, UUID idempotencyKey, CreateOrderRequest request
    ) {
        boolean created = insertIfAbsent(userId, idempotencyKey, request);

        Order order = orderRepository
            .findByUserIdAndIdempotencyKey(userId, idempotencyKey)
            .orElseThrow();

        if (created) {
            eventPublisher.publish(
                new OrderCreatedEvent(UUID.randomUUID(), OrderDto.of(order))
            );
        } else if (!matchesRequest(order, request)) {
            throw new IdempotencyConflictException("Conflicting orders for the same operation");
        }
        return OrderResponse.of(order);
    }

    @Transactional
    boolean insertIfAbsent(UUID userId, UUID idempotencyKey, CreateOrderRequest request) {
        return orderRepository.insertIfAbsent(
            userId,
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
        return order.getPortfolioId().equals(request.portfolioId())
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
    void setOrderApproved(UUID orderId) {
        transitionState(orderId, OrderState.PENDING_APPROVAL, OrderState.PENDING_EXECUTION);
    }

    @Transactional
    void setOrderRejected(UUID orderId) {
        transitionState(orderId, OrderState.PENDING_APPROVAL, OrderState.REJECTED);
    }

    @Transactional
    void setOrderExecuted(UUID orderId) {
        transitionState(orderId, OrderState.PENDING_EXECUTION, OrderState.EXECUTED);
    }

    @Transactional
    public void approveOrder(OrderDto orderDto) {
        Order order = orderRepository.findByIdForUpdate(orderDto.id()).orElseThrow(
            () -> new OrderNotFoundException("Order was not found")
        );
        if (!matchesOrder(order, orderDto)) {
            throw new OrderMismatchException("Order did not match with existing.");
        }
        OrderState state = order.getState();
        if (state == OrderState.PENDING_EXECUTION || state == OrderState.EXECUTED) {
            return;
        }
        if (state != OrderState.PENDING_APPROVAL) {
            throw new IllegalStateException("Order is not pending approval");
        }
        order.setState(OrderState.PENDING_EXECUTION);
    }

    @Transactional
    public void rejectOrder(UUID orderId, OrderRejectionReason rejectionReason) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElseThrow(
            () -> new OrderNotFoundException("Order was not found")
        );
        OrderState state = order.getState();
        if (state == OrderState.REJECTED) {
            if (order.getRejectionReason() != rejectionReason) {
                throw new IdempotencyConflictException("The given rejection reason does not match the previous");
            }
            return;
        }
        if (state != OrderState.PENDING_APPROVAL) {
            throw new IllegalStateException("Order is not pending approval");
        }
        order.setRejectionReason(rejectionReason);
        order.setState(OrderState.REJECTED);
    }

    @Transactional
    public void executeOrder(Trade trade) {
        Order order = orderRepository.findByIdForUpdate(trade.orderId()).orElseThrow(
            () -> new OrderNotFoundException("Order was not found")
        );
        OrderState state = order.getState();
        if (state != OrderState.PENDING_EXECUTION && state != OrderState.EXECUTED) {
            throw new InvalidStateTransitionException("Order cannot be executed from state " + state);
        }
        if (!matchesOrder(order, trade)) {
            throw new IdempotencyConflictException("Trade does not match the order");
        }
        if (state == OrderState.EXECUTED) {
            verifyRecordedExecution(trade);
            return;
        }
        int inserted = orderExecutionRepository.insertIfAbsent(
            trade.tradeId(), trade.orderId(), trade.executionPrice(), trade.executionQuantity()
        );
        if (inserted == 0) {
            verifyRecordedExecution(trade);
        }
        order.setState(OrderState.EXECUTED);
    }

    private boolean matchesOrder(Order order, Trade trade) {
        return order.getUserId().equals(trade.userId())
            && order.getPortfolioId().equals(trade.portfolioId())
            && order.getAsset().equals(trade.asset())
            && order.getSide() == trade.side()
            && order.getQuantity().equals(trade.orderQuantity())
            && order.getQuantity().equals(trade.executionQuantity());
    }

    private boolean matchesOrder(Order order, OrderDto orderDto) {
        return order.getUserId().equals(orderDto.userId())
            && order.getPortfolioId().equals(orderDto.portfolioId())
            && order.getAsset().equals(orderDto.asset())
            && order.getSide() == orderDto.side()
            && order.getQuantity().equals(orderDto.quantity())
            && order.getType().equals(orderDto.type());
    }

    private void verifyRecordedExecution(Trade trade) {
        OrderExecution execution = orderExecutionRepository.findById(trade.tradeId()).orElseThrow(
            () -> new IdempotencyConflictException("No recorded execution for trade " + trade.tradeId())
        );
        if (!execution.getOrder().getId().equals(trade.orderId())
            || !execution.getExecutionQuantity().equals(trade.executionQuantity())
            || execution.getExecutionPrice().compareTo(trade.executionPrice()) != 0) {
            throw new IdempotencyConflictException("Trade does not match the recorded execution");
        }
    }
}
