package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.domain.AppliedTrade;
import ivan.tradebrim.portfolio.domain.ApprovedOrder;
import ivan.tradebrim.portfolio.domain.ProcessedOrder;
import ivan.tradebrim.portfolio.dto.Order;
import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.dto.Trade;
import ivan.tradebrim.portfolio.enums.OrderDecision;
import ivan.tradebrim.portfolio.enums.OrderRejectionReason;
import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderType;
import ivan.tradebrim.portfolio.exception.TradeForExecutedOrderException;
import ivan.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import ivan.tradebrim.portfolio.messaging.publisher.EventPublisher;
import ivan.tradebrim.portfolio.repository.AppliedTradeRepository;
import ivan.tradebrim.portfolio.repository.ApprovedOrderRepository;
import ivan.tradebrim.portfolio.repository.ProcessedOrderRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.NotImplementedException;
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
    private final PortfolioService portfolioService;
    private final PositionService positionService;
    private final PricesService pricesService;
    private final ProcessedOrderRepository processedOrderRepository;
    private final AppliedTradeRepository appliedTradeRepository;

    BigDecimal getPriceForAsset(String asset) {
        PriceRecord priceRecord = pricesService.getPriceRecord(asset);
        if (priceRecord == null) {
            return null;
        }
        BigDecimal price = priceRecord.price();
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            return null;
        }
        return priceRecord.price();
    }

    void approveBuyOrder(ProcessedOrder processedOrder, Order order, BigDecimal reservedCash) {
        eventPublisher.publish(new OrderApprovedEvent(UUID.randomUUID(), order));
        processedOrder.setReservedCash(reservedCash);
    }

    void approveSellOrder(ProcessedOrder processedOrder, Order order, BigInteger reservedQuantity) {
        eventPublisher.publish(new OrderApprovedEvent(UUID.randomUUID(), order));
        processedOrder.setReservedQuantity(reservedQuantity);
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
            order.id(), order.asset()
        );
        if (processedOrderOpt.isEmpty()) {
            return;
        }
        ProcessedOrder processedOrder = processedOrderOpt.get();
        if (!portfolioService.existsByIdAndUserId(order.portfolioId(), order.userId())) {
            rejectOrder(processedOrder, OrderRejectionReason.PORTFOLIO_NOT_FOUND);
            return;
        }
        if(order.type() != OrderType.MARKET) {
            throw new NotImplementedException();
        }
        if (order.side() == OrderSide.BUY) {
            processBuyOrder(processedOrder, order);
        } else if (order.side() == OrderSide.SELL) {
            processSellOrder(processedOrder, order);
        }
    }

    @Transactional
    void processBuyOrder(ProcessedOrder processedOrder, Order order) {
        BigDecimal price = getPriceForAsset(order.asset());
        if (price == null) {
            rejectOrder(processedOrder, OrderRejectionReason.UNKNOWN_MARKET_PRICE);
            return;
        }
        BigDecimal totalCost = price.multiply(new BigDecimal(order.quantity()));

        boolean reserved = portfolioService.tryReserveCash(order.portfolioId(), totalCost);
        if (reserved) {
            approveBuyOrder(processedOrder, order, totalCost);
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

    @Transactional
    public void applyTrade(Trade trade) {
        Optional<AppliedTrade> appliedTradeOptional = appliedTradeRepository.insertIfNotExists(
            trade.tradeId(), trade.orderId());
        if (appliedTradeOptional.isEmpty()) {
            return;
        }

        ProcessedOrder processedOrder = processedOrderRepository.findById(trade.orderId()).orElseThrow();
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
        portfolioService.tryWithdrawCash(trade.portfolioId(), totalCost);
        portfolioService.tryReleaseCash(trade.portfolioId(), processedOrder.getReservedCash());
        positionService.addQuantity(
            trade.portfolioId(), trade.asset(), trade.executionQuantity()
        );
    }

    @Transactional
    void applySellTrade(Trade trade, ProcessedOrder processedOrder) {
        BigDecimal totalCost = trade.executionPrice().multiply(new BigDecimal(trade.executionQuantity()));
        portfolioService.addCash(trade.portfolioId(), totalCost);
        positionService.tryWithdrawQuantity(
            trade.portfolioId(), trade.asset(), trade.executionQuantity()
        );
        positionService.tryReleaseReservedQuantity(
            trade.portfolioId(), trade.asset(), processedOrder.getReservedQuantity()
        );
    }
}
