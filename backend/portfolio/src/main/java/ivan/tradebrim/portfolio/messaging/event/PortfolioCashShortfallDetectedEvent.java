package ivan.tradebrim.portfolio.messaging.event;

import java.math.BigDecimal;
import java.util.UUID;

public record PortfolioCashShortfallDetectedEvent(
    UUID eventId,
    UUID portfolioId,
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
}
