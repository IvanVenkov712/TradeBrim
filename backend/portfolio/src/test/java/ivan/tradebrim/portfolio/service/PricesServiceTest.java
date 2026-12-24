package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.repository.MarketPriceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PricesServiceTest {
    private static final String ASSET = "AAPL";

    @Mock
    private MarketPriceRepository marketPrices;

    @InjectMocks
    private PricesService service;

    @Test
    void returnsNoUsablePriceWhenPriceIsMissing() {
        when(marketPrices.findPrice(ASSET)).thenReturn(Optional.empty());

        assertThat(service.findUsablePrice(ASSET)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-12.50"})
    void returnsNoUsablePriceWhenPriceIsNonPositive(String price) {
        when(marketPrices.findPrice(ASSET)).thenReturn(Optional.of(new BigDecimal(price)));

        assertThat(service.findUsablePrice(ASSET)).isEmpty();
    }

    @Test
    void returnsTheStoredPositivePrice() {
        var price = new BigDecimal("12.50");
        when(marketPrices.findPrice(ASSET)).thenReturn(Optional.of(price));

        assertThat(service.findUsablePrice(ASSET)).contains(price);
    }

    @Test
    void storesTheEventTimestampWithNanosecondPrecision() {
        var price = new BigDecimal("12.50");
        var timestamp = LocalDateTime.of(2026, 1, 1, 0, 0, 1, 123_456_789);

        service.updatePrice(new PriceRecord(ASSET, price, timestamp));

        verify(marketPrices).upsertIfNewer(ASSET, price, new BigDecimal("1767225601.123456789"));
    }
}
