package com.tradebrim.order.service;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.dto.OrderFilter;
import com.tradebrim.order.dto.OrderResponse;
import com.tradebrim.order.repository.OrderRepository;
import com.tradebrim.order.repository.specification.OrderSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OrderService {
    private final OrderRepository orderRepository;

    public Page<OrderResponse> search(OrderFilter filter, Pageable pageable) {

        return orderRepository.findAll(OrderSpecifications.filter(filter), pageable)
            .map(OrderResponse::of);
    }
}
