package com.tradebrim.execution.repository.specification;

import com.tradebrim.execution.domain.Trade;
import com.tradebrim.execution.dto.TradeFilter;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class TradeSpecifications {
    public static Specification<Trade> filter(UUID userId, TradeFilter filter) {
        return ((root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            var order = root.join("order");
            predicates.add(cb.equal(order.get("userId"), userId));

            if (filter.tradeId() != null) {
                predicates.add(cb.equal(root.get("id"), filter.tradeId()));
            }
            if (filter.orderId() != null) {
                predicates.add(cb.equal(order.get("id"), filter.orderId()));
            }
            if (filter.portfolioId() != null) {
                predicates.add(cb.equal(order.get("portfolioId"), filter.portfolioId()));
            }
            if (filter.minPrice() != null) {
                predicates.add(cb.ge(root.get("executionPrice"), filter.minPrice()));
            }
            if (filter.maxPrice() != null) {
                predicates.add(cb.le(root.get("executionPrice"), filter.maxPrice()));
            }
            if (filter.minQuantity() != null) {
                predicates.add(cb.ge(root.get("executionQuantity"), filter.minQuantity()));
            }
            if (filter.maxQuantity() != null) {
                predicates.add(cb.le(root.get("executionQuantity"), filter.maxQuantity()));
            }
            if (filter.asset() != null) {
                predicates.add(cb.like(
                    cb.lower(order.get("asset")),
                    "%" + filter.asset().toLowerCase(Locale.ROOT) + "%"
                ));
            }
            if (filter.side() != null) {
                predicates.add(cb.equal(order.get("side"), filter.side()));
            }
            if (filter.type() != null) {
                predicates.add(cb.equal(order.get("type"), filter.type()));
            }
            if (filter.state() != null) {
                predicates.add(cb.equal(order.get("state"), filter.state()));
            }
            if (filter.createdAfter() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), filter.createdAfter()));
            }
            if (filter.createdBefore() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), filter.createdBefore()));
            }
            if (filter.updatedAfter() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("updatedAt"), filter.updatedAfter()));
            }
            if (filter.updatedBefore() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("updatedAt"), filter.updatedBefore()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));

        });
    }
}
