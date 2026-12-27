package com.tradebrim.execution.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "processed_events")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProcessedEvent {
    @Id
    @Getter
    private UUID id;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    @Getter
    private Instant processedAt;

    public ProcessedEvent(UUID id) {
        this.id = id;
    }
}
