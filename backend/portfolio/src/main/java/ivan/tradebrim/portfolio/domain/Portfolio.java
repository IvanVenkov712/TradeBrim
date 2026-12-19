package ivan.tradebrim.portfolio.domain;

import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "portfolios",
    check = {
        @CheckConstraint(
            name = "chk_reserved_cash",
            constraint = """
                reserved_cash >= 0
                AND
                reserved_cash <= cash
                """
        )
    },
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_name_user_id",
            columnNames = {"name", "user_id"}
        )
    }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Portfolio {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Getter
    private UUID id;

    @Getter
    @Column(nullable = false)
    private String name;

    @Getter
    @Column(nullable = false, name = "user_id")
    private UUID userId;

    @Getter
    @Column(nullable = false)
    private BigDecimal cash;

    @Getter
    @Setter
    @Column(nullable = false, name = "reserved_cash")
    private BigDecimal reservedCash;

    @OneToMany(mappedBy = "portfolio")
    @Getter
    private List<Position> positions;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    public Portfolio(UUID userId, String name, BigDecimal cash){
        this.userId = userId;
        this.name = name;
        this.cash = cash;
        this.reservedCash = BigDecimal.ZERO;
    }
}

