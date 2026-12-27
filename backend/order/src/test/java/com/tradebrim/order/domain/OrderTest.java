package com.tradebrim.order.domain;

import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.enums.OrderType;
import com.tradebrim.order.exception.IdempotencyConflictException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigInteger;
import java.util.UUID;

import static com.tradebrim.order.enums.OrderRejectionReason.INSUFFICIENT_CASH;
import static com.tradebrim.order.enums.OrderRejectionReason.UNKNOWN_MARKET_PRICE;
import static com.tradebrim.order.enums.OrderState.PENDING_APPROVAL;
import static com.tradebrim.order.enums.OrderState.PENDING_EXECUTION;
import static com.tradebrim.order.enums.OrderState.REJECTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {
    @Test
    void approvesPendingOrder() {
        var order = orderIn(PENDING_APPROVAL);

        order.approve();

        assertThat(order.getState()).isEqualTo(PENDING_EXECUTION);
        assertThat(order.getRejectionReason()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = OrderState.class, names = {"PENDING_EXECUTION", "EXECUTED"})
    void acceptsRepeatedApproval(OrderState state) {
        var order = orderIn(state);

        order.approve();

        assertThat(order.getState()).isEqualTo(state);
    }

    @Test
    void cannotApproveRejectedOrder() {
        var order = orderIn(PENDING_APPROVAL);
        order.reject(INSUFFICIENT_CASH);

        assertThatThrownBy(order::approve).isInstanceOf(IllegalStateException.class);
        assertThat(order.getState()).isEqualTo(REJECTED);
        assertThat(order.getRejectionReason()).isEqualTo(INSUFFICIENT_CASH);
    }

    @Test
    void rejectsPendingOrderAndRecordsReason() {
        var order = orderIn(PENDING_APPROVAL);

        order.reject(INSUFFICIENT_CASH);

        assertThat(order.getState()).isEqualTo(REJECTED);
        assertThat(order.getRejectionReason()).isEqualTo(INSUFFICIENT_CASH);
    }

    @Test
    void acceptsRepeatedRejectionWithSameReason() {
        var order = orderIn(PENDING_APPROVAL);
        order.reject(INSUFFICIENT_CASH);

        order.reject(INSUFFICIENT_CASH);

        assertThat(order.getState()).isEqualTo(REJECTED);
        assertThat(order.getRejectionReason()).isEqualTo(INSUFFICIENT_CASH);
    }

    @Test
    void detectsRepeatedRejectionWithDifferentReason() {
        var order = orderIn(PENDING_APPROVAL);
        order.reject(INSUFFICIENT_CASH);

        assertThatThrownBy(() -> order.reject(UNKNOWN_MARKET_PRICE))
            .isInstanceOf(IdempotencyConflictException.class);
        assertThat(order.getState()).isEqualTo(REJECTED);
        assertThat(order.getRejectionReason()).isEqualTo(INSUFFICIENT_CASH);
    }

    @ParameterizedTest
    @EnumSource(value = OrderState.class, names = {"PENDING_EXECUTION", "EXECUTED"})
    void cannotRejectApprovedOrExecutedOrder(OrderState state) {
        var order = orderIn(state);

        assertThatThrownBy(() -> order.reject(INSUFFICIENT_CASH))
            .isInstanceOf(IllegalStateException.class);
        assertThat(order.getState()).isEqualTo(state);
        assertThat(order.getRejectionReason()).isNull();
    }

    private Order orderIn(OrderState state) {
        return new Order(UUID.randomUUID(), UUID.randomUUID(), BigInteger.ONE,
            "AAPL", OrderSide.BUY, OrderType.MARKET, state);
    }
}
