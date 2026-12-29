package com.tradebrim.portfolio.repository;

import com.tradebrim.portfolio.domain.Outbox;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface OutboxRepository extends JpaRepository<Outbox, UUID> {
}
