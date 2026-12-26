package com.tradebrim.order.repository.specification;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.dto.OrderFilter;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class OrderSpecifications {
    public static Specification<Order> filter(UUID userId, OrderFilter filter) {
        return ((root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.orderId() != null) {
                predicates.add(cb.equal(root.get("id"), filter.orderId()));
            }
            if (userId != null) {
                predicates.add(cb.equal(root.get("userId"), userId));
            }
            if (filter.minQuantity() != null) {
                predicates.add(cb.ge(root.get("quantity"), filter.minQuantity()));
            }
            if (filter.maxQuantity() != null) {
                predicates.add(cb.le(root.get("quantity"), filter.maxQuantity()));
            }
            if (filter.asset() != null) {
                predicates.add(cb.like(
                    cb.lower(root.get("asset")),
                    "%" + filter.asset().toLowerCase(Locale.ROOT) + "%"
                ));
            }
            if (filter.side() != null) {
                predicates.add(cb.equal(root.get("side"), filter.side()));
            }
            if (filter.type() != null) {
                predicates.add(cb.equal(root.get("type"), filter.type()));
            }
            if (filter.state() != null) {
                predicates.add(cb.equal(root.get("state"), filter.state()));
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
                predicates.add(cb.greaterThanOrEqualTo(root.get("updatedAt"), filter.updatedBefore()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));

        });
    }
}
