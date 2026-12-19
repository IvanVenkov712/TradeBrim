package ivan.tradebrim.portfolio.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigInteger;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="positions",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_position_portfolio_asset",
            columnNames = {"portfolio_id", "asset"}
        )
    },
    check = {
        @CheckConstraint(
            name = "chk_reserved_quantity",
            constraint = """
                reserved_quantity >= 0
                AND reserved_quantity <= quantity
                """
        )
    }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Position {
    @Id
    @GeneratedValue(strategy= GenerationType.UUID)
    @Getter
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    @JoinColumn(name = "portfolio_id", nullable = false)
    @Getter
    private Portfolio portfolio;

    @Column(nullable = false)
    @Getter
    private String asset;

    @Column(nullable = false,
        check = @CheckConstraint(
            name = "chk_quantity",
            constraint = "quantity >= 0"
        )
    )
    @Getter
    private BigInteger quantity;

    @Column(nullable = false, name = "reserved_quantity")
    @Getter
    private BigInteger reservedQuantity;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    public Position(Portfolio portfolio, String asset, BigInteger quantity) {
        this.portfolio = portfolio;
        this.asset = asset;
        this.quantity = quantity;
        this.reservedQuantity = BigInteger.ZERO;
    }
}
