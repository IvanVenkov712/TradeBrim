package ivan.tradebrim.portfolio.dto;

import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderType;
import ivan.tradebrim.portfolio.messaging.event.OrderExecutedEvent;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;

public record Trade (
    UUID tradeId,
    UUID orderId,
    UUID userId,
    UUID portfolioId,
    String asset,
    OrderSide side,
    BigInteger orderQuantity,
    BigInteger executionQuantity,
    BigDecimal executionPrice
){ }
