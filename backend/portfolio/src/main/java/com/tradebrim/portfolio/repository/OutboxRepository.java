package com.tradebrim.portfolio.repository;

import com.tradebrim.portfolio.domain.Outbox;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface OutboxRepository extends JpaRepository<Outbox, UUID> {
    @NativeQuery("""
        INSERT INTO outbox (
            id,
            aggregatetype,
            aggregateid,
            type,
            payload
        )
        VALUES (
            :id,
            :topic,
            :key,
            :eventType,
            CAST(:payload AS JSONB)
        )
        """
    )
    int saveFromEvent(
        @Param("eventId") UUID eventId,
        @Param("topic") String topic,
        @Param("key") String key,
        @Param("eventType") String eventType,
        @Param("payload") Object payload
    );
}
