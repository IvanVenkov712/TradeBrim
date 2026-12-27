package com.tradebrim.portfolio.messaging.handler;

import com.tradebrim.portfolio.dto.PriceRecord;
import com.tradebrim.portfolio.messaging.event.PriceUpdatedEvent;
import com.tradebrim.portfolio.service.PricesService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MarketDataEventHandlerTest {
    @Test
    void forwardsAssetPriceAndTimestampToPricesService() {
        var prices = mock(PricesService.class);
        var handler = new MarketDataEventHandler(prices);
        var event = new PriceUpdatedEvent("AAPL", new BigDecimal("12.50"),
            Instant.parse("2026-01-01T00:00:01.123456789Z"));

        handler.handlePriceUpdate(event);

        verify(prices).updatePrice(new PriceRecord(event.asset(), event.price(), event.timestamp()));
    }
}
