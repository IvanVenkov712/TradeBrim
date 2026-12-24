package ivan.tradebrim.portfolio.repository;

import ivan.tradebrim.portfolio.support.PostgresTestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(showSql = false)
@Import(PostgresTestcontainersConfiguration.class)
class MarketPriceRepositoryIT {
    @Autowired
    private MarketPriceRepository prices;

    @Test
    void acceptsNewerPriceAtNanosecondPrecisionAndIgnoresOlderOrEqualUpdates() {
        var asset = "AAPL";
        var firstTime = new BigDecimal("1767225600.123456780");
        var newerTime = new BigDecimal("1767225600.123456781");

        assertThat(prices.findPrice(asset)).isEmpty();
        prices.upsertIfNewer(asset, new BigDecimal("100.00"), firstTime);
        assertThat(prices.findPrice(asset))
            .hasValueSatisfying(price -> assertThat(price).isEqualByComparingTo("100.00"));

        prices.upsertIfNewer(asset, new BigDecimal("101.25"), newerTime);
        prices.upsertIfNewer(asset, new BigDecimal("99.00"), firstTime);
        prices.upsertIfNewer(asset, new BigDecimal("105.00"), newerTime);

        var stored = prices.findById(asset).orElseThrow();
        assertThat(stored.getPrice()).isEqualByComparingTo("101.25");
        assertThat(stored.getEventTimeEpochSeconds()).isEqualByComparingTo(newerTime);
    }
}
