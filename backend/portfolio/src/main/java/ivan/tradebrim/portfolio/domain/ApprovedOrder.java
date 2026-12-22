package ivan.tradebrim.portfolio.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;

@Entity
@Table(name = "approved_orders")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApprovedOrder {
    @Id
    @Getter
    private UUID id;

    @Column(nullable = false)
    @Getter
    private String asset;

    @Column(nullable = false)
    @Getter
    private BigDecimal reservedCash;

    @Column(nullable = false)
    @Getter
    private BigInteger reservedQuantity;

    @Column(nullable = false)
    @Getter
    @Setter
    private boolean executed;

    public ApprovedOrder(UUID id, String asset, BigDecimal reservedCash, BigInteger reservedQuantity) {
        this.id = id;
        this.asset = asset;
        this.reservedCash = reservedCash;
        this.reservedQuantity = reservedQuantity;
        this.executed = false;
    }
}
