package com.tradebrim.order.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_executions")
@NoArgsConstructor
@Getter
public class OrderExecution {
    @Id
    private UUID tradeId;

    @ManyToOne
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(nullable = false)
    private BigDecimal executionPrice;

    @Column(nullable = false)
    private BigInteger executionQuantity;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    @Getter
    private Instant processedAt;

    public OrderExecution(
        UUID tradeId, Order order, BigDecimal executionPrice, BigInteger executionQuantity
    ) {
        this.tradeId = tradeId;
        this.order = order;
        this.executionPrice = executionPrice;
        this.executionQuantity = executionQuantity;
    }

}
