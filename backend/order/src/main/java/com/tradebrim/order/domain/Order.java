package com.tradebrim.order.domain;

import com.tradebrim.order.enums.OrderRejectionReason;
import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.enums.OrderType;
import com.tradebrim.order.exception.IdempotencyConflictException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigInteger;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders", uniqueConstraints = {
    @UniqueConstraint(
        name = "uk_user_id_idempotency_key",
        columnNames = {"user_id", "idempotency_key"}
    )
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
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

    @Enumerated(EnumType.STRING)
    @Column(nullable = true)
    @Setter
    private OrderRejectionReason rejectionReason;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @Column(nullable = false, updatable = false)
    @Setter
    private UUID idempotencyKey;

    // @Version
    // @Column(nullable = false)
    // private Long version;

    public void approve() {
        if (state == OrderState.PENDING_EXECUTION || state == OrderState.EXECUTED) {
            return;
        }

        if (state != OrderState.PENDING_APPROVAL) {
            throw new IllegalStateException("Order is not pending approval");
        }

        state = OrderState.PENDING_EXECUTION;
    }

    public void reject(OrderRejectionReason rejectionReason) {
        if (state == OrderState.REJECTED) {
            if (this.rejectionReason != rejectionReason) {
                throw new IdempotencyConflictException("The given rejection reason does not match the previous");
            }
            return;
        }
        if (state != OrderState.PENDING_APPROVAL) {
            throw new IllegalStateException("Order is not pending approval");
        }
        this.rejectionReason = rejectionReason;
        state = OrderState.REJECTED;
    }


    public Order(
        UUID userId,
        UUID portfolioId,
        BigInteger quantity,
        String asset,
        OrderSide side,
        OrderType type,
        OrderState state
    ) {
        this.userId = userId;
        this.portfolioId = portfolioId;
        this.quantity = quantity;
        this.asset = asset;
        this.side = side;
        this.type = type;
        this.state = state;
    }
}
