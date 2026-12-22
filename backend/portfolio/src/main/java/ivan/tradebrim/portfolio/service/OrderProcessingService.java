package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.domain.ApprovedOrder;
import ivan.tradebrim.portfolio.dto.Order;
import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.dto.Trade;
import ivan.tradebrim.portfolio.enums.OrderRejectionReason;
import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderType;
import ivan.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import ivan.tradebrim.portfolio.messaging.publisher.EventPublisher;
import ivan.tradebrim.portfolio.repository.ApprovedOrderRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.NotImplementedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderProcessingService {
    private final EventPublisher eventPublisher;
    private final PortfolioService portfolioService;
    private final PositionService positionService;
    private final PricesService pricesService;
    private final ApprovedOrderRepository approvedOrderRepository;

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

    void approveOrder(Order order) {
        eventPublisher.publish(new OrderApprovedEvent(UUID.randomUUID(), order));
    }

    void rejectOrder(Order order, OrderRejectionReason reason) {
        eventPublisher.publish(
            new OrderRejectedEvent(
                UUID.randomUUID(), order.id(), reason
            )
        );
    }

    void saveApprovedOrder(Order order, BigDecimal reservedCash, BigInteger reservedQuantity) {
        approvedOrderRepository.save(new ApprovedOrder(
            order.id(), order.asset(), reservedCash, reservedQuantity
        ));
    }

    @Transactional
    public void processCreatedOrder(Order order) {
        if (!portfolioService.existsByIdAndUserId(order.portfolioId(), order.userId())) {
            rejectOrder(order, OrderRejectionReason.PORTFOLIO_NOT_FOUND);
            return;
        }
        if(order.type() != OrderType.MARKET) {
            throw new NotImplementedException();
        }
        if (order.side() == OrderSide.BUY) {
            processBuyOrder(order);
        } else if (order.side() == OrderSide.SELL) {
            processSellOrder(order);
        }
    }

    @Transactional
    void processBuyOrder(Order order) {
        BigDecimal price = getPriceForAsset(order.asset());
        if (price == null) {
            rejectOrder(order, OrderRejectionReason.UNKNOWN_MARKET_PRICE);
            return;
        }
        BigDecimal totalCost = price.multiply(new BigDecimal(order.quantity()));

        boolean reserved = portfolioService.tryReserveCash(order.portfolioId(), totalCost);
        if (reserved) {
            saveApprovedOrder(order, totalCost, BigInteger.ZERO);
            approveOrder(order);
        } else {
            rejectOrder(order, OrderRejectionReason.INSUFFICIENT_CASH);
        }
    }

    @Transactional
    void processSellOrder(Order order) {
        boolean reserved = positionService.tryReserveQuantity(
            order.portfolioId(), order.asset(), order.quantity()
        );

        if (reserved) {
            saveApprovedOrder(order, BigDecimal.ZERO, order.quantity());
            approveOrder(order);
        } else {
            rejectOrder(order, OrderRejectionReason.INSUFFICIENT_POSITION);
        }
    }

    @Transactional
    public void applyTrade(Trade trade) {
        ApprovedOrder approvedOrder = approvedOrderRepository.findById(trade.orderId()).orElseThrow();
        if (trade.side() == OrderSide.BUY) {
            applyBuyTrade(trade, approvedOrder);
        } else if (trade.side() == OrderSide.SELL) {
            applySellTrade(trade, approvedOrder);
        }
        approvedOrder.setExecuted(true);
        approvedOrderRepository.save(approvedOrder);
    }

    @Transactional
    void applyBuyTrade(Trade trade, ApprovedOrder approvedOrder) {
        BigDecimal totalCost = trade.executionPrice().multiply(new BigDecimal(trade.executionQuantity()));
        portfolioService.tryWithdrawCash(trade.portfolioId(), totalCost);
        portfolioService.tryReleaseCash(trade.portfolioId(), approvedOrder.getReservedCash());
        positionService.addQuantity(
            trade.portfolioId(), trade.asset(), trade.executionQuantity()
        );
    }

    @Transactional
    void applySellTrade(Trade trade, ApprovedOrder approvedOrder) {
        BigDecimal totalCost = trade.executionPrice().multiply(new BigDecimal(trade.executionQuantity()));
        portfolioService.addCash(trade.portfolioId(), totalCost);
        positionService.tryWithdrawQuantity(
            trade.portfolioId(), trade.asset(), trade.executionQuantity()
        );
        positionService.tryReleaseReservedQuantity(
            trade.portfolioId(), trade.asset(), approvedOrder.getReservedQuantity()
        );
    }
}
