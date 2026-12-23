package ivan.tradebrim.portfolio.repository;

import ivan.tradebrim.portfolio.domain.MarketPrice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;

public interface MarketPriceRepository extends JpaRepository<MarketPrice, String> {
    @Query("SELECT p.price FROM MarketPrice p WHERE p.asset = :asset")
    Optional<BigDecimal> findPrice(@Param("asset") String asset);

    @Modifying
    @Query(value = """
        INSERT INTO latest_market_prices (asset, price, event_time_epoch_seconds)
        VALUES (:asset, :price, :eventTime)
        ON CONFLICT (asset) DO UPDATE
        SET price = EXCLUDED.price,
            event_time_epoch_seconds = EXCLUDED.event_time_epoch_seconds
        WHERE EXCLUDED.event_time_epoch_seconds > latest_market_prices.event_time_epoch_seconds
        """, nativeQuery = true)
    void upsertIfNewer(
        @Param("asset") String asset,
        @Param("price") BigDecimal price,
        @Param("eventTime") BigDecimal eventTime
    );
}
