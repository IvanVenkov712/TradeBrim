package com.tradebrim.execution.service;

import com.tradebrim.execution.domain.ApprovedOrder;
import com.tradebrim.execution.domain.Trade;
import com.tradebrim.execution.dto.Order;
import com.tradebrim.execution.dto.TradeDto;
import com.tradebrim.execution.enums.OrderSide;
import com.tradebrim.execution.enums.OrderState;
import com.tradebrim.execution.enums.OrderType;
import com.tradebrim.execution.exception.IdempotencyConflictException;
import com.tradebrim.execution.exception.PriceNotFoundException;
import com.tradebrim.execution.messaging.event.OrderExecutedEvent;
import com.tradebrim.execution.messaging.publisher.EventPublisher;
import com.tradebrim.execution.repository.ApprovedOrderRepository;
import com.tradebrim.execution.repository.TradeRepository;
import org.apache.commons.lang3.NotImplementedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;

@ExtendWith(MockitoExtension.class)
class OrderExecutionServiceTest {
    @Mock
    private PricesService pricesService;
    @Mock
    private ApprovedOrderRepository approvedOrderRepository;
    @Mock
    private TradeRepository tradeRepository;
    @Mock
    private EventPublisher eventPublisher;
    @InjectMocks
    private OrderExecutionService service;

    @ParameterizedTest
    @EnumSource(value = OrderSide.class, names = {"BUY", "SELL"})
    void executesFullMarketOrderAtStoredPriceAndPublishesTrade(OrderSide side) {
        Order order = order(side, OrderType.MARKET);
        ApprovedOrder approvedOrder = recordedOrder(order, order.quantity(), OrderState.PENDING_EXECUTION);
        stubInsert(order, 1);
        when(approvedOrderRepository.findByIdForUpdate(order.id())).thenReturn(Optional.of(approvedOrder));
        BigDecimal price = new BigDecimal("101.75");
        when(pricesService.findUsablePrice(order.asset())).thenReturn(Optional.of(price));
        UUID tradeId = UUID.randomUUID();
        when(tradeRepository.save(any(Trade.class))).thenAnswer(invocation -> {
            Trade trade = invocation.getArgument(0);
            setField(trade, "id", tradeId);
            return trade;
        });

        service.executeOrder(order);

        var saved = ArgumentCaptor.forClass(Trade.class);
        var published = ArgumentCaptor.forClass(OrderExecutedEvent.class);
        var calls = inOrder(tradeRepository, eventPublisher);
        calls.verify(tradeRepository).save(saved.capture());
        calls.verify(eventPublisher).publish(published.capture());
        calls.verifyNoMoreInteractions();
        assertThat(approvedOrder.getState()).isEqualTo(OrderState.EXECUTED);
        assertThat(saved.getValue().getOrder()).isSameAs(approvedOrder);
        assertThat(saved.getValue().getExecutionQuantity()).isEqualTo(order.quantity());
        assertThat(saved.getValue().getExecutionPrice()).isEqualByComparingTo(price);
        assertThat(published.getValue().eventId()).isNotNull();
        assertThat(published.getValue().trade()).isEqualTo(new TradeDto(
            tradeId, order.id(), order.userId(), order.portfolioId(), order.asset(), order.side(),
            order.quantity(), order.quantity(), price
        ));
    }

    @Test
    void missingPriceDoesNotSaveOrPublishTrade() {
        Order order = order(OrderSide.BUY, OrderType.MARKET);
        ApprovedOrder approvedOrder = recordedOrder(order, order.quantity(), OrderState.PENDING_EXECUTION);
        stubInsert(order, 1);
        when(approvedOrderRepository.findByIdForUpdate(order.id())).thenReturn(Optional.of(approvedOrder));
        when(pricesService.findUsablePrice(order.asset())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.executeOrder(order)).isInstanceOf(PriceNotFoundException.class);

        assertThat(approvedOrder.getState()).isEqualTo(OrderState.PENDING_EXECUTION);
        verifyNoInteractions(tradeRepository, eventPublisher);
    }

    @Test
    void unsupportedOrderTypeDoesNotLookUpPriceOrExecute() {
        Order order = order(OrderSide.BUY, OrderType.LIMIT);

        assertThatThrownBy(() -> service.executeOrder(order)).isInstanceOf(NotImplementedException.class);

        verifyNoInteractions(pricesService, tradeRepository, eventPublisher);
    }

    @Test
    void equivalentApprovalForExecutedOrderDoesNotRepriceOrExecuteAgain() {
        Order order = order(OrderSide.BUY, OrderType.MARKET);
        ApprovedOrder approvedOrder = recordedOrder(order, order.quantity(), OrderState.EXECUTED);
        stubInsert(order, 0);
        when(approvedOrderRepository.findByIdForUpdate(order.id())).thenReturn(Optional.of(approvedOrder));

        service.executeOrder(order);

        assertThat(approvedOrder.getState()).isEqualTo(OrderState.EXECUTED);
        verifyNoInteractions(pricesService, tradeRepository, eventPublisher);
    }

    @Test
    void conflictingApprovalForExecutedOrderFailsWithoutAnotherTrade() {
        Order order = order(OrderSide.BUY, OrderType.MARKET);
        ApprovedOrder approvedOrder = recordedOrder(order, BigInteger.valueOf(8), OrderState.EXECUTED);
        stubInsert(order, 0);
        when(approvedOrderRepository.findByIdForUpdate(order.id())).thenReturn(Optional.of(approvedOrder));

        assertThatThrownBy(() -> service.executeOrder(order)).isInstanceOf(IdempotencyConflictException.class);

        assertThat(approvedOrder.getState()).isEqualTo(OrderState.EXECUTED);
        verifyNoInteractions(pricesService, tradeRepository, eventPublisher);
    }

    private void stubInsert(Order order, int insertedRows) {
        when(approvedOrderRepository.insertIfAbsent(
            order.id(), order.userId(), order.portfolioId(), order.quantity(), order.asset(),
            order.side().name(), order.type().name()
        )).thenReturn(insertedRows);
    }

    private static Order order(OrderSide side, OrderType type) {
        return new Order(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), BigInteger.valueOf(7),
            "ACME", side, type, OrderState.PENDING_EXECUTION
        );
    }

    private static ApprovedOrder recordedOrder(Order order, BigInteger quantity, OrderState state) {
        return new ApprovedOrder(
            order.id(), order.userId(), order.portfolioId(), quantity, order.asset(), order.side(),
            order.type(), state
        );
    }
}
