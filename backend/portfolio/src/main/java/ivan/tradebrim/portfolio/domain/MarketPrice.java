package ivan.tradebrim.portfolio.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "latest_market_prices")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class MarketPrice {
    @Id
    @Column(columnDefinition = "text")
    private String asset;

    @Column(nullable = false)
    private BigDecimal price;

    @Column(name = "event_time_epoch_seconds", nullable = false, precision = 26, scale = 9)
    private BigDecimal eventTimeEpochSeconds;
}
