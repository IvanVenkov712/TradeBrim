package com.tradebrim.execution.service;

import com.tradebrim.execution.domain.ApprovedOrder;
import com.tradebrim.execution.domain.Trade;
import com.tradebrim.execution.dto.Order;
import com.tradebrim.execution.dto.TradeDto;
import com.tradebrim.execution.enums.OrderState;
import com.tradebrim.execution.enums.OrderType;
import com.tradebrim.execution.exception.IdempotencyConflictException;
import com.tradebrim.execution.exception.PriceNotFoundException;
import com.tradebrim.execution.messaging.event.OrderExecutedEvent;
import com.tradebrim.execution.messaging.publisher.EventPublisher;
import com.tradebrim.execution.repository.ApprovedOrderRepository;
import com.tradebrim.execution.repository.TradeRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.NotImplementedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderExecutionService {
    private final PricesService pricesService;
    private final ApprovedOrderRepository approvedOrderRepository;
    private final TradeRepository tradeRepository;
    private final EventPublisher eventPublisher;

    @Transactional
    public void executeOrder(Order order) {
        boolean inserted = insertIfAbsent(order);
        if (order.type() != OrderType.MARKET) {
            throw new NotImplementedException("Currently only market orders are supported");
        }
        ApprovedOrder approvedOrder = approvedOrderRepository.findByIdForUpdate(order.id()).
            orElseThrow();

        if (inserted) {
            BigDecimal price = getPrice(order.asset());
            Trade trade = new Trade(approvedOrder, order.quantity(), price);
            approvedOrder.setState(OrderState.EXECUTED);
            tradeRepository.save(trade);
            eventPublisher.publish(new OrderExecutedEvent(
                UUID.randomUUID(), TradeDto.of(trade)
            ));
        } else {
            if (!matchesApprovedOrder(order, approvedOrder)) {
                throw new IdempotencyConflictException("Mismatch with recorded order detected");
            } if (approvedOrder.getState() != OrderState.EXECUTED) {
                throw new IllegalStateException("recorded order is not in executed state");
            }
        }
    }

    private boolean matchesApprovedOrder(Order order, ApprovedOrder approvedOrder) {
        return order.id().equals(approvedOrder.getId()) &&
            order.userId().equals(approvedOrder.getUserId()) &&
            order.portfolioId().equals(approvedOrder.getPortfolioId()) &&
            order.asset().equals(approvedOrder.getAsset()) &&
            order.quantity().equals(approvedOrder.getQuantity()) &&
            order.side() == approvedOrder.getSide() &&
            order.type() == approvedOrder.getType();
    }

    private boolean insertIfAbsent(Order order) {
        return approvedOrderRepository.insertIfAbsent(
            order.id(),
            order.userId(),
            order.portfolioId(),
            order.quantity(),
            order.asset(),
            order.side().name(),
            order.type().name()
        ) > 0;
    }

    private BigDecimal getPrice(String asset) {
        return pricesService.findUsablePrice(asset).orElseThrow(
            () -> new PriceNotFoundException("Usable price was not found for asset " + asset)
        );
    }
}
