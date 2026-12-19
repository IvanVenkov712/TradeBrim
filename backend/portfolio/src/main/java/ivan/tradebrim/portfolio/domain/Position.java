package ivan.tradebrim.portfolio.domain;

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

import java.math.BigInteger;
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

    @ManyToOne(fetch = FetchType.LAZY)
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
}
