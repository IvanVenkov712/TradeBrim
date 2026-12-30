package com.tradebrim.portfolio.messaging.event;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Signals a negative cash balance after BUY settlement. Kafka publication is attempted
 * after the settlement transaction commits.
 *
 * @param eventId the event ID
 * @param portfolioId the portfolio with negative cash, used as the Kafka key
 * @param userId the user who placed the order
 * @param orderId the settled order's ID
 * @param tradeId the applied trade's ID
 * @param cashBalance the resulting negative cash balance
 * @param shortfallAmount the absolute value of the resulting cash balance
 * @param currency the balance currency, currently USD
 */
public record PortfolioCashShortfallDetectedEvent(
    UUID eventId,
    UUID portfolioId,
    @NotNull UUID userId,
    UUID orderId,
    UUID tradeId,
    BigDecimal cashBalance,
    BigDecimal shortfallAmount,
    String currency
) implements Event {
    @Override
    public String topic() {
        return "portfolio-events";
    }

    @Override
    public String key() {
        return portfolioId.toString();
    }

    @Override
    public String type() {
        return "portfolio-cash-shortfall-detected";
    }
}
