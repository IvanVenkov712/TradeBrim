package com.tradebrim.portfolio.service;

import com.tradebrim.portfolio.domain.AppliedTrade;
import com.tradebrim.portfolio.domain.ProcessedOrder;
import com.tradebrim.portfolio.dto.Order;
import com.tradebrim.portfolio.dto.Trade;
import com.tradebrim.portfolio.enums.OrderDecision;
import com.tradebrim.portfolio.enums.OrderRejectionReason;
import com.tradebrim.portfolio.enums.OrderSide;
import com.tradebrim.portfolio.enums.OrderType;
import com.tradebrim.portfolio.exception.IdempotencyConflictException;
import com.tradebrim.portfolio.exception.InvalidTradeException;
import com.tradebrim.portfolio.exception.TradeForExecutedOrderException;
import com.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import com.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import com.tradebrim.portfolio.messaging.event.PortfolioCashShortfallDetectedEvent;
import com.tradebrim.portfolio.messaging.publisher.EventPublisher;
import com.tradebrim.portfolio.repository.AppliedTradeRepository;
import com.tradebrim.portfolio.repository.ProcessedOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Optional;
import java.util.UUID;

/**
 * Reserves portfolio resources for market orders and settles full fills reported by Order Execution.
 */
@Service
@RequiredArgsConstructor
public class OrderProcessingService {
    private final EventPublisher eventPublisher;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final PortfolioService portfolioService;
    private final PositionService positionService;
    private final PricesService pricesService;
    private final ProcessedOrderRepository processedOrderRepository;
    private final AppliedTradeRepository appliedTradeRepository;

    @Value("${app.order-rules.reservation-buffer:0.05}")
    private BigDecimal reservationBuffer;

    void approveBuyOrder(ProcessedOrder processedOrder, Order order, BigDecimal reservedCash) {
        eventPublisher.publish(new OrderApprovedEvent(UUID.randomUUID(), order));
        processedOrder.setReservedCash(reservedCash);
        processedOrder.setDecision(OrderDecision.APPROVED);
    }

    void approveSellOrder(ProcessedOrder processedOrder, Order order, BigInteger reservedQuantity) {
        eventPublisher.publish(new OrderApprovedEvent(UUID.randomUUID(), order));
        processedOrder.setReservedQuantity(reservedQuantity);
        processedOrder.setDecision(OrderDecision.APPROVED);
    }

    @Transactional
    void rejectOrder(ProcessedOrder order, OrderRejectionReason reason) {
        order.setDecision(OrderDecision.REJECTED);
        eventPublisher.publish(
            new OrderRejectedEvent(
                UUID.randomUUID(), order.getId(), reason
            )
        );
    }

    /**
     * Checks portfolio ownership and reserves either the estimated BUY cost plus the configured
     * buffer or the requested SELL quantity. Records the decision in the reservation transaction
     * and submits the corresponding Kafka event asynchronously during that transaction.
     * An already recorded order ID skips both reservation and publication.
     *
     * @param order the order received from Order Management
     */
    @Transactional
    public void processCreatedOrder(Order order) {
        Optional<ProcessedOrder> processedOrderOpt = processedOrderRepository.insertIfNotExists(
            order.id(), order.userId(), order.portfolioId(), order.quantity(), order.asset(),
            order.side().name(), order.type().name()
        );
        if (processedOrderOpt.isEmpty()) {
            if (!matchesSaved(order)) {
                throw new IdempotencyConflictException("Received order does not match saved");
            }
            return;
        }
        ProcessedOrder processedOrder = processedOrderOpt.get();
        if (!portfolioService.existsByIdAndUserId(order.portfolioId(), order.userId())) {
            rejectOrder(processedOrder, OrderRejectionReason.PORTFOLIO_NOT_FOUND);
            return;
        }
        if (order.type() != OrderType.MARKET) {
            rejectOrder(processedOrder, OrderRejectionReason.UNSUPPORTED_ORDER_TYPE);
            return;
        }
        if (order.side() == OrderSide.BUY) {
            processBuyOrder(processedOrder, order);
        } else if (order.side() == OrderSide.SELL) {
            processSellOrder(processedOrder, order);
        }
    }

    boolean matchesSaved(Order order) {
        ProcessedOrder saved = processedOrderRepository.findById(order.id())
            .orElseThrow();

        return order.userId().equals(saved.getUserId()) &&
            order.portfolioId().equals(saved.getPortfolio().getId()) &&
            order.asset().equals(saved.getAsset()) &&
            order.quantity().equals(saved.getQuantity()) &&
            order.side() == saved.getSide() &&
            order.type() == saved.getType();

    }

    @Transactional
    void processBuyOrder(ProcessedOrder processedOrder, Order order) {
        Optional<BigDecimal> price = pricesService.findUsablePrice(order.asset());
        if (price.isEmpty()) {
            rejectOrder(processedOrder, OrderRejectionReason.UNKNOWN_MARKET_PRICE);
            return;
        }
        BigDecimal totalCost = price.get().multiply(new BigDecimal(order.quantity()));

        BigDecimal reservedAmount = totalCost.multiply(reservationBuffer.add(BigDecimal.ONE));
        boolean reserved = portfolioService.tryReserveCash(order.portfolioId(), reservedAmount);
        if (reserved) {
            approveBuyOrder(processedOrder, order, reservedAmount);
        } else {
            rejectOrder(processedOrder, OrderRejectionReason.INSUFFICIENT_CASH);
        }
    }

    @Transactional
    void processSellOrder(ProcessedOrder processedOrder, Order order) {
        boolean reserved = positionService.tryReserveQuantity(
            order.portfolioId(), order.asset(), order.quantity()
        );

        if (reserved) {
            approveSellOrder(processedOrder, order, order.quantity());
        } else {
            rejectOrder(processedOrder, OrderRejectionReason.INSUFFICIENT_POSITION);
        }
    }

    void validateTrade(Trade trade, ProcessedOrder processedOrder) {
        if (processedOrder.getDecision() != OrderDecision.APPROVED) {
            throw new InvalidTradeException("Trade's order is not approved");
        }
        if (!trade.orderId().equals(processedOrder.getId())) {
            throw new InvalidTradeException("Trade order ID does not match processed order ID");
        }
        if (!trade.userId().equals(processedOrder.getUserId())) {
            throw new InvalidTradeException("Trade user ID does not match processed order user ID");
        }
        if (!trade.portfolioId().equals(processedOrder.getPortfolio().getId())) {
            throw new InvalidTradeException("Trade portfolio ID does not match processed order portfolio ID");
        }
        if (!trade.orderQuantity().equals(processedOrder.getQuantity())) {
            throw new InvalidTradeException("Trade quantity does not match processed order quantity");
        }
        if (trade.executionQuantity().compareTo(processedOrder.getQuantity()) != 0) {
            throw new InvalidTradeException("Trade execution quantity must not exceed processed order quantity");
        }
        if (!trade.asset().equals(processedOrder.getAsset())) {
            throw new InvalidTradeException("Trade asset does not match processed order asset");
        }
        if (!trade.side().equals(processedOrder.getSide())) {
            throw new InvalidTradeException("Trade side does not match processed order side");
        }
    }

    /**
     * Settles a full fill at its reported execution price. Updates cash and positions, releases
     * the reservation, and records the execution in one database transaction. A BUY can create
     * a position and can leave cash negative, in which case it raises a cash shortfall event.
     *
     * <p>After validation against the approved order, a previously applied trade ID for that
     * order skips settlement. This duplicate check does not compare execution prices.
     *
     * @param trade the execution reported by Order Execution
     * @throws InvalidTradeException if the trade conflicts with its recorded order or the
     *         required balance or reservation updates cannot be made
     * @throws TradeForExecutedOrderException if a different trade ID already settled the order
     */
    @Transactional
    public void applyTrade(Trade trade) {
        Optional<AppliedTrade> appliedTradeOptional = appliedTradeRepository.insertIfNotExists(
            trade.tradeId(), trade.orderId());
        ProcessedOrder processedOrder = processedOrderRepository.findById(trade.orderId()).orElseThrow();
        validateTrade(trade, processedOrder);

        if (appliedTradeOptional.isEmpty()) {
            AppliedTrade oldAppliedTrade = appliedTradeRepository.findById(trade.tradeId()).orElseThrow();
            if (!trade.orderId().equals(oldAppliedTrade.getOrder().getId())) {
                throw new InvalidTradeException("The trade's order contradicts with the processed trade's order");
            }
            return;
        }

        if (processedOrderRepository.testAndSetExecuted(processedOrder.getId()) == 0) {
            throw new TradeForExecutedOrderException("The trade's order is already executed");
        }

        if (trade.side() == OrderSide.BUY) {
            applyBuyTrade(trade, processedOrder);
        } else if (trade.side() == OrderSide.SELL) {
            applySellTrade(trade, processedOrder);
        }
    }

    @Transactional
    void applyBuyTrade(Trade trade, ProcessedOrder processedOrder) {
        BigDecimal totalCost = trade.executionPrice().multiply(new BigDecimal(trade.executionQuantity()));
        if (!portfolioService.tryReleaseCash(trade.portfolioId(), processedOrder.getReservedCash())) {
            throw new InvalidTradeException("Failed to release reserved cash for the buy trade");
        }

        BigDecimal cashBalance = portfolioService.withdrawCash(trade.portfolioId(), totalCost)
            .orElseThrow(() -> new InvalidTradeException("Failed to withdraw cash for the buy trade"));
        positionService.addQuantity(
            trade.portfolioId(), trade.asset(), trade.executionQuantity()
        );
        if (cashBalance.signum() < 0) {
            applicationEventPublisher.publishEvent(new PortfolioCashShortfallDetectedEvent(
                UUID.randomUUID(), trade.portfolioId(), trade.orderId(), trade.tradeId(),
                cashBalance, cashBalance.abs(), "USD"
            ));
        }
    }

    @Transactional
    void applySellTrade(Trade trade, ProcessedOrder processedOrder) {
        BigDecimal totalCost = trade.executionPrice().multiply(new BigDecimal(trade.executionQuantity()));
        if(!portfolioService.tryAddCash(trade.portfolioId(), totalCost)) {
            throw new InvalidTradeException("Failed to add cash for the sell trade");
        }
        if (!positionService.tryReleaseReservedQuantity(
            trade.portfolioId(), trade.asset(), processedOrder.getReservedQuantity()
        )) {
            throw new InvalidTradeException("Failed to release reserved quantity for the sell trade");
        }
        if (!positionService.tryWithdrawQuantity(
            trade.portfolioId(), trade.asset(), trade.executionQuantity()
        )) {
            throw new InvalidTradeException("Failed to withdraw quantity for the sell trade");
        }
    }
}
