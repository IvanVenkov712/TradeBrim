package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.domain.ApprovedOrder;
import ivan.tradebrim.portfolio.dto.Order;
import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.enums.OrderRejectionReason;
import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderType;
import ivan.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import ivan.tradebrim.portfolio.messaging.publisher.EventPublisher;
import ivan.tradebrim.portfolio.repository.ApprovedOrderRepository;
import lombok.RequiredArgsConstructor;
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

    @Transactional
    void processBuyOrder(Order order) {
        PriceRecord priceRecord = pricesService.getPriceRecord(order.asset());
        if (priceRecord == null) {
            eventPublisher.publish(
                new OrderRejectedEvent(
                    UUID.randomUUID(), order.id(), OrderRejectionReason.UNKNOWN_MARKET_PRICE
                )
            );
            return;
        }
        BigDecimal price = priceRecord.price();
        BigDecimal totalCost = price.multiply(new BigDecimal(order.quantity()));

        boolean reserved = portfolioService.tryReserveCash(order.portfolioId(), totalCost);
        if (reserved) {
            approvedOrderRepository.save(new ApprovedOrder(
                order.id(), order.asset(), totalCost, BigInteger.ZERO
            ));
            eventPublisher.publish(new OrderApprovedEvent(UUID.randomUUID(), order));
        } else {
            eventPublisher.publish(
                new OrderRejectedEvent(
                    UUID.randomUUID(), order.id(), OrderRejectionReason.INSUFFICIENT_CASH
                )
            );
        }
    }

    @Transactional
    void processSellOrder(Order order) {
        boolean reserved = positionService.tryReserveQuantity(
            order.portfolioId(), order.asset(), order.quantity()
        );

        if (reserved) {
            approvedOrderRepository.save(new ApprovedOrder(
                order.id(), order.asset(), BigDecimal.ZERO, order.quantity()
            ));
            eventPublisher.publish(new OrderApprovedEvent(UUID.randomUUID(), order));
        } else {
            eventPublisher.publish(
                new OrderRejectedEvent(
                    UUID.randomUUID(), order.id(), OrderRejectionReason.INSUFFICIENT_POSITION
                )
            );
        }
    }

    @Transactional
    public void processOrder(OrderCreatedEvent event) {
        Order order = event.order();
        if (order.side() == OrderSide.BUY) {
            processBuyOrder(order);
        } else if (order.side() == OrderSide.SELL) {
            processSellOrder(order);
        }
    }
}
