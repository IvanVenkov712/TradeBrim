package ivan.tradebrim.portfolio.messaging.handler;

import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.messaging.event.PriceUpdatedEvent;
import ivan.tradebrim.portfolio.service.PricesService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MarketDataEventHandlerTest {
    @Test
    void forwardsAssetPriceAndTimestampToPricesService() {
        var prices = mock(PricesService.class);
        var handler = new MarketDataEventHandler(prices);
        var event = new PriceUpdatedEvent("AAPL", new BigDecimal("12.50"),
            LocalDateTime.of(2026, 1, 1, 0, 0, 1, 123_456_789));

        handler.handlePriceUpdate(event);

        verify(prices).updatePrice(new PriceRecord(event.asset(), event.price(), event.timestamp()));
    }
}
