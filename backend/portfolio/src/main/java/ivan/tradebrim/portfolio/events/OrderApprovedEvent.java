package ivan.tradebrim.portfolio.events;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;

public record OrderApprovedEvent(
    UUID eventId,
    Long orderId,
    BigDecimal reservedCash
){ }
