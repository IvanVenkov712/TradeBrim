package com.tradebrim.order.controller;

import com.tradebrim.order.dto.CreateOrderRequest;
import com.tradebrim.order.dto.OrderDto;
import com.tradebrim.order.dto.OrderFilter;
import com.tradebrim.order.dto.OrderResponse;
import com.tradebrim.order.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {
    private final OrderService orderService;

    @PostMapping("create")
    @PreAuthorize("hasRole('TRADER')")
    public ResponseEntity<OrderResponse> createOrder(
        @AuthenticationPrincipal Jwt jwt,
        @RequestHeader("Idempotency-Key") UUID idempotencyKey,
        @Valid @RequestBody CreateOrderRequest request
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(
            orderService.createOrder(userId, idempotencyKey, request)
        );
    }

    @GetMapping
    @PreAuthorize("hasRole('TRADER')")
    public Page<OrderResponse> search(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @ModelAttribute OrderFilter filter,
        @PageableDefault(
            size = 20,
            sort = "createdAt",
            direction = Sort.Direction.DESC
        ) Pageable pageable
    ) {
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Page offset exceeds the maximum supported value"
            );
        }

        Sort sort = pageable.getSort();
        if (sort.getOrderFor("id") == null) {
            pageable = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                sort.and(Sort.by(Sort.Direction.ASC, "id"))
            );
        }

        UUID userId = UUID.fromString(jwt.getSubject());
        return orderService.search(userId, filter, pageable);
    }

    @GetMapping("/{orderId}")
    @PreAuthorize("hasRole('TRADER')")
    public ResponseEntity<OrderResponse> getOrder(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable UUID orderId
    ) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(
            orderService.getById(userId, orderId)
        );
    }
}
