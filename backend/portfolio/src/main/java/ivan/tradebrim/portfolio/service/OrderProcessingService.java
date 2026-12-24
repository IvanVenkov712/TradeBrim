package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.domain.AppliedTrade;
import ivan.tradebrim.portfolio.domain.ProcessedOrder;
import ivan.tradebrim.portfolio.dto.Order;
import ivan.tradebrim.portfolio.dto.Trade;
import ivan.tradebrim.portfolio.enums.OrderDecision;
import ivan.tradebrim.portfolio.enums.OrderRejectionReason;
import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderType;
import ivan.tradebrim.portfolio.exception.InvalidTradeException;
import ivan.tradebrim.portfolio.exception.TradeForExecutedOrderException;
import ivan.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import ivan.tradebrim.portfolio.messaging.event.PortfolioCashShortfallDetectedEvent;
import ivan.tradebrim.portfolio.messaging.publisher.EventPublisher;
import ivan.tradebrim.portfolio.repository.AppliedTradeRepository;
import ivan.tradebrim.portfolio.repository.ProcessedOrderRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.NotImplementedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Optional;
import java.util.UUID;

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

    @Transactional
    public void processCreatedOrder(Order order) {
        Optional<ProcessedOrder> processedOrderOpt = processedOrderRepository.insertIfNotExists(
            order.id(), order.userId(), order.portfolioId(), order.quantity(), order.asset(),
            order.side().name()
        );
        if (processedOrderOpt.isEmpty()) {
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
        // Temporarily allow a smaller execution quantity until full partial-fill support is implemented.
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
