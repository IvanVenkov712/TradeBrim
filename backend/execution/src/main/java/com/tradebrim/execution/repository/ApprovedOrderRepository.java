package com.tradebrim.execution.repository;

import com.tradebrim.execution.domain.ApprovedOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ApprovedOrderRepository extends JpaRepository<ApprovedOrder, UUID> {
}
