package ivan.tradebrim.portfolio.domain;

import ivan.tradebrim.portfolio.enums.OrderDecision;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "processed_orders")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Getter
public class ProcessedOrder {
    @Id
    private UUID id;

    @Column(nullable = false)
    private String asset;

    @Column(nullable = false)
    @Setter
    private BigDecimal reservedCash;

    @Column(nullable = false)
    @Setter
    private BigInteger reservedQuantity;

    @Column(nullable = false)
    @Setter
    private boolean executed;

    @Column(nullable = true)
    @Enumerated(EnumType.STRING)
    @Setter
    private OrderDecision decision;

    @OneToMany(mappedBy = "portfolio")
    @Getter
    private List<AppliedTrade> trades;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;
}
