package com.tradebrim.portfolio.domain;

import com.tradebrim.portfolio.messaging.event.Event;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox")
@NoArgsConstructor
public class Outbox {
    @Id
    UUID id;

    @Column(nullable = false, name = "aggregatetype")
    String aggregateType;

    @Column(nullable = false, name = "aggregateid")
    String aggregateId;

    @Column(nullable = false)
    String type;

    @Column(nullable = false,
        columnDefinition = "JSONB"
    )
    Object payload;

    @CreationTimestamp
    @Column(nullable = false, updatable = false, name = "created_at")
    private Instant createdAt;

    public Outbox(
        UUID id,
        String aggregateType,
        String aggregateId,
        String type,
        Object payload
    ) {
        this.id = id;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.type = type;
        this.payload = payload;
    }
}
