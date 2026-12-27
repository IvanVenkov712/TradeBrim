package com.tradebrim.execution.domain;

import com.tradebrim.execution.enums.OrderSide;
import com.tradebrim.execution.enums.OrderState;
import com.tradebrim.execution.enums.OrderType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigInteger;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "approved_orders")
@NoArgsConstructor
@Getter
public class ApprovedOrder {
    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private UUID portfolioId;

    @Column(nullable = false)
    private BigInteger quantity;

    @Column(nullable = false)
    private String asset;

    @Enumerated(EnumType.STRING)
    private OrderSide side;

    @Enumerated(EnumType.STRING)
    private OrderType type;

    @Enumerated(EnumType.STRING)
    @Setter
    private OrderState state;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    public ApprovedOrder(
        UUID id,
        UUID userId,
        UUID portfolioId,
        BigInteger quantity,
        String asset,
        OrderSide side,
        OrderType type,
        OrderState state
    ) {
        this.id = id;
        this.userId = userId;
        this.portfolioId = portfolioId;
        this.quantity = quantity;
        this.asset = asset;
        this.side = side;
        this.type = type;
        this.state = state;
    }
}
