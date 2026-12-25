package com.tradebrim.order.controller;

import com.tradebrim.order.dto.CreateOrderRequest;
import com.tradebrim.order.dto.OrderDto;
import com.tradebrim.order.dto.OrderFilter;
import com.tradebrim.order.dto.OrderResponse;
import com.tradebrim.order.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {
    private final OrderService orderService;

    @PostMapping("create")
    public ResponseEntity<OrderResponse> createOrder(
        @RequestHeader("Idempotency-Key") UUID idempotencyKey,
        @Valid @RequestBody CreateOrderRequest request
    ) {
        return ResponseEntity.ok(
            orderService.createOrder(request, idempotencyKey)
        );
    }

    @GetMapping
    public Page<OrderResponse> search(
        @Valid @ModelAttribute OrderFilter filter,
        @PageableDefault(
            size = 20,
            sort = "createdAt",
            direction = Sort.Direction.DESC
        ) Pageable pageable
    ) {
        return orderService.search(filter, pageable);
    }
}
