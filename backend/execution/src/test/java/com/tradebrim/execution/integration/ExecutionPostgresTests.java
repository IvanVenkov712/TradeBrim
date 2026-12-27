package com.tradebrim.execution.integration;

import com.tradebrim.execution.dto.Order;
import com.tradebrim.execution.dto.PriceRecord;
import com.tradebrim.execution.dto.TradeDto;
import com.tradebrim.execution.enums.OrderSide;
import com.tradebrim.execution.enums.OrderState;
import com.tradebrim.execution.enums.OrderType;
import com.tradebrim.execution.exception.IdempotencyConflictException;
import com.tradebrim.execution.messaging.event.OrderApprovedEvent;
import com.tradebrim.execution.messaging.event.OrderExecutedEvent;
import com.tradebrim.execution.messaging.publisher.EventPublisher;
import com.tradebrim.execution.service.OrderExecutionEventService;
import com.tradebrim.execution.service.PricesService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@ActiveProfiles("test")
@Import(ExecutionPostgresTests.PostgresConfiguration.class)
class ExecutionPostgresTests {
    private static final Instant PRICE_TIME = Instant.parse("2026-01-02T10:00:00Z");
    private static final BigDecimal ORIGINAL_PRICE = new BigDecimal("101.75");
    private static final BigDecimal UPDATED_PRICE = new BigDecimal("105.25");
    private static final BigInteger QUANTITY = BigInteger.valueOf(7);
    private static final Duration WAIT = Duration.ofSeconds(10);

    @Autowired
    private OrderExecutionEventService execution;
    @Autowired
    private PricesService prices;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private TransactionTemplate transactions;
    @Autowired
    private EntityManager entityManager;
    @MockitoBean(enforceOverride = true)
    private EventPublisher publisher;

    @Test
    void redeliveredEventKeepsOriginalTradeAndProcessingRecord() {
        OrderApprovedEvent approval = approvalWithPrice();
        execution.processOrderApprovedEvent(approval);
        TradeDto original = committedTrade(approval.order());
        var processedAt = jdbc.sql("select processed_at from processed_events where id = :id")
            .param("id", approval.eventId()).query(OffsetDateTime.class).single();
        updatePrice(approval.order());

        execution.processOrderApprovedEvent(approval);

        assertThat(jdbc.sql("select processed_at from processed_events where id = :id")
            .param("id", approval.eventId()).query(OffsetDateTime.class).single()).isEqualTo(processedAt);
        assertThat(committedTrade(approval.order())).isEqualTo(original);
        assertSinglePublication(original);
    }

    @Test
    void equivalentApprovalWithNewEventIdKeepsOriginalTrade() {
        OrderApprovedEvent first = approvalWithPrice();
        execution.processOrderApprovedEvent(first);
        TradeDto original = committedTrade(first.order());
        updatePrice(first.order());
        OrderApprovedEvent second = new OrderApprovedEvent(UUID.randomUUID(), first.order());

        execution.processOrderApprovedEvent(second);

        assertThat(processedEventCount(first.eventId())).isOne();
        assertThat(processedEventCount(second.eventId())).isOne();
        assertThat(committedTrade(first.order())).isEqualTo(original);
        assertSinglePublication(original);
    }

    @Test
    void conflictingApprovalRollsBackItsProcessingRecord() {
        OrderApprovedEvent first = approvalWithPrice();
        execution.processOrderApprovedEvent(first);
        Order order = first.order();
        TradeDto original = committedTrade(order);
        Order changed = new Order(
            order.id(), order.userId(), order.portfolioId(), BigInteger.valueOf(8),
            order.asset(), order.side(), order.type(), order.state()
        );
        OrderApprovedEvent conflicting = new OrderApprovedEvent(UUID.randomUUID(), changed);

        assertThatThrownBy(() -> execution.processOrderApprovedEvent(conflicting))
            .isInstanceOf(IdempotencyConflictException.class);

        assertThat(processedEventCount(first.eventId())).isOne();
        assertThat(processedEventCount(conflicting.eventId())).isZero();
        assertThat(committedTrade(order)).isEqualTo(original);
        assertSinglePublication(original);
    }

    @ParameterizedTest(name = "concurrent approvals with same event ID: {0}")
    @ValueSource(booleans = {true, false})
    void concurrentApprovalsProduceOneTrade(boolean sameEventId) throws Exception {
        OrderApprovedEvent first = approvalWithPrice();
        OrderApprovedEvent second = sameEventId ? first : new OrderApprovedEvent(UUID.randomUUID(), first.order());
        var competingPid = new CompletableFuture<Integer>();

        try (var executor = Executors.newSingleThreadExecutor()) {
            Future<?> competing = transactions.execute(status -> {
                int firstPid = backendPid();
                execution.processOrderApprovedEvent(first);
                Future<?> task = executor.submit(() -> transactions.executeWithoutResult(competingStatus -> {
                    competingPid.complete(backendPid());
                    execution.processOrderApprovedEvent(second);
                }));
                int secondPid = competingPid.orTimeout(WAIT.toMillis(), TimeUnit.MILLISECONDS).join();

                // Keep the first transaction open until PostgreSQL confirms the second is waiting on it.
                await().pollInSameThread().atMost(WAIT).until(() -> jdbc.sql(
                    "select :first = any(pg_blocking_pids(:second))"
                ).param("first", firstPid).param("second", secondPid).query(Boolean.class).single());
                return task;
            });
            competing.get(WAIT.toMillis(), TimeUnit.MILLISECONDS);
        }

        assertThat(processedEventCount(first.eventId())).isOne();
        assertThat(processedEventCount(second.eventId())).isOne();
        assertSinglePublication(committedTrade(first.order()));
    }

    @Test
    void synchronousFailureRollsBackFlushedWritesAndAllowsSameEventToRetry() {
        OrderApprovedEvent approval = approvalWithPrice();
        Order order = approval.order();
        var failure = new IllegalStateException("Injected failure before Kafka send");
        doAnswer(invocation -> {
            entityManager.flush();
            assertThat(processedEventCount(approval.eventId())).isOne();
            TradeDto pending = storedTrade(order);
            assertThat(invocation.<OrderExecutedEvent>getArgument(0).trade()).isEqualTo(pending);
            throw failure;
        }).doNothing().when(publisher).publish(any(OrderExecutedEvent.class));

        assertThatThrownBy(() -> execution.processOrderApprovedEvent(approval)).isSameAs(failure);

        assertThat(processedEventCount(approval.eventId())).isZero();
        assertThat(jdbc.sql("select state from approved_orders where id = :id")
            .param("id", order.id()).query(String.class).optional()).isEmpty();
        assertThat(jdbc.sql("select id from trades where order_id = :id")
            .param("id", order.id()).query(UUID.class).list()).isEmpty();
        clearInvocations(publisher);

        execution.processOrderApprovedEvent(approval);

        assertThat(processedEventCount(approval.eventId())).isOne();
        assertSinglePublication(committedTrade(order));
    }

    private OrderApprovedEvent approvalWithPrice() {
        String asset = "ASSET-" + UUID.randomUUID();
        prices.updatePrice(new PriceRecord(asset, ORIGINAL_PRICE, PRICE_TIME));
        Order order = new Order(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), QUANTITY,
            asset, OrderSide.BUY, OrderType.MARKET, OrderState.PENDING_EXECUTION
        );
        return new OrderApprovedEvent(UUID.randomUUID(), order);
    }

    private void updatePrice(Order order) {
        prices.updatePrice(new PriceRecord(order.asset(), UPDATED_PRICE, PRICE_TIME.plusSeconds(60)));
        assertThat(prices.findUsablePrice(order.asset())).contains(UPDATED_PRICE);
    }

    private int backendPid() {
        return jdbc.sql("select pg_backend_pid()").query(Integer.class).single();
    }

    private long processedEventCount(UUID eventId) {
        return jdbc.sql("select count(*) from processed_events where id = :id")
            .param("id", eventId).query(Long.class).single();
    }

    private TradeDto committedTrade(Order order) {
        TradeDto trade = storedTrade(order);
        assertThat(trade.orderQuantity()).isEqualTo(order.quantity());
        assertThat(trade.executionQuantity()).isEqualTo(order.quantity());
        assertThat(trade.executionPrice()).isEqualByComparingTo(ORIGINAL_PRICE);
        return trade;
    }

    private TradeDto storedTrade(Order order) {
        assertThat(jdbc.sql("select state from approved_orders where id = :id")
            .param("id", order.id()).query(String.class).single()).isEqualTo(OrderState.EXECUTED.name());
        List<TradeDto> trades = jdbc.sql("""
            select t.id, t.order_id, o.user_id, o.portfolio_id, o.asset, o.side,
                   o.quantity, t.execution_quantity, t.execution_price
            from trades t join approved_orders o on o.id = t.order_id
            where t.order_id = :id
            """).param("id", order.id()).query((row, rowNum) -> new TradeDto(
            row.getObject("id", UUID.class), row.getObject("order_id", UUID.class),
            row.getObject("user_id", UUID.class), row.getObject("portfolio_id", UUID.class),
            row.getString("asset"), OrderSide.valueOf(row.getString("side")),
            row.getBigDecimal("quantity").toBigIntegerExact(),
            row.getBigDecimal("execution_quantity").toBigIntegerExact(), row.getBigDecimal("execution_price")
        )).list();
        assertThat(trades).hasSize(1);
        return trades.getFirst();
    }

    private void assertSinglePublication(TradeDto trade) {
        var event = ArgumentCaptor.forClass(OrderExecutedEvent.class);
        verify(publisher).publish(event.capture());
        verifyNoMoreInteractions(publisher);
        assertThat(event.getValue().trade()).isEqualTo(trade);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class PostgresConfiguration {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgresContainer() {
            return new PostgreSQLContainer("postgres:latest");
        }
    }
}
