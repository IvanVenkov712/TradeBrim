package com.tradebrim.order.integration;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.dto.CreateOrderRequest;
import com.tradebrim.order.dto.OrderDto;
import com.tradebrim.order.dto.Trade;
import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderType;
import com.tradebrim.order.exception.IdempotencyConflictException;
import com.tradebrim.order.messaging.event.OrderApprovedEvent;
import com.tradebrim.order.messaging.event.OrderCreatedEvent;
import com.tradebrim.order.messaging.event.OrderExecutedEvent;
import com.tradebrim.order.messaging.event.OrderRejectedEvent;
import com.tradebrim.order.messaging.publisher.EventPublisher;
import com.tradebrim.order.repository.OrderExecutionRepository;
import com.tradebrim.order.repository.OrderRepository;
import com.tradebrim.order.repository.ProcessedEventRepository;
import com.tradebrim.order.service.OrderEventService;
import com.tradebrim.order.service.OrderService;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.security.interfaces.RSAPublicKey;
import java.sql.SQLException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.tradebrim.order.enums.OrderRejectionReason.INSUFFICIENT_CASH;
import static com.tradebrim.order.enums.OrderState.EXECUTED;
import static com.tradebrim.order.enums.OrderState.PENDING_APPROVAL;
import static com.tradebrim.order.enums.OrderState.PENDING_EXECUTION;
import static com.tradebrim.order.enums.OrderState.REJECTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@AutoConfigureMockMvc
@Import(OrderPostgresIT.PostgresConfiguration.class)
@MockitoBean(types = {RSAPublicKey.class, JwtDecoder.class})
class OrderPostgresIT {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private OrderService orderService;
    @Autowired
    private OrderEventService events;
    @Autowired
    private OrderRepository orders;
    @Autowired
    private OrderExecutionRepository executions;
    @Autowired
    private ProcessedEventRepository processedEvents;
    @MockitoBean
    private EventPublisher publisher;

    @Test
    void migratedSchemaEnforcesOrderKeyAndRequiredVersion() {
        var order = createOrder();
        assertSqlState("23505", () -> jdbc.update("""
            INSERT INTO orders (user_id, portfolio_id, quantity, asset, side, type, state, idempotency_key)
            SELECT user_id, portfolio_id, quantity, asset, side, type, state, idempotency_key
            FROM orders WHERE id = ?
            """, order.getId()));
        assertSqlState("23502", () -> jdbc.update(
            "UPDATE orders SET version = NULL WHERE id = ?", order.getId()));
        assertThat(storedOrder(order.getId()).getVersion()).isZero();
    }

    @Test
    void concurrentEquivalentHttpRequestsCreateOneOrderAndPublishOnce() throws Exception {
        var owner = UUID.randomUUID();
        var portfolio = UUID.randomUUID();
        var key = UUID.randomUUID();
        var publishingBackend = new CompletableFuture<Integer>();
        var allowCommit = new CountDownLatch(1);
        doAnswer(invocation -> {
            publishingBackend.complete(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
            if (!allowCommit.await(20, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to commit the first order");
            }
            return null;
        }).when(publisher).publish(isA(OrderCreatedEvent.class));

        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> createOverHttp(owner, portfolio, key, 2));
            try {
                var backend = publishingBackend.get(10, TimeUnit.SECONDS);
                var second = workers.submit(() -> createOverHttp(owner, portfolio, key, 2));
                // Hold the first transaction open until PostgreSQL sees the competing insert wait for it.
                await().atMost(Duration.ofSeconds(10)).until(() -> Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1 FROM pg_stat_activity WHERE ? = ANY(pg_blocking_pids(pid))
                    )
                    """, Boolean.class, backend)));
                allowCommit.countDown();

                var firstResponse = first.get(10, TimeUnit.SECONDS).andExpect(status().isOk());
                var secondResponse = second.get(10, TimeUnit.SECONDS).andExpect(status().isOk());
                var order = orders.findByUserIdAndIdempotencyKey(owner, key).orElseThrow();
                firstResponse.andExpect(jsonPath("$.id").value(order.getId().toString()));
                secondResponse.andExpect(jsonPath("$.id").value(order.getId().toString()));
                assertThat(order.getState()).isEqualTo(PENDING_APPROVAL);
                assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM orders WHERE user_id = ? AND idempotency_key = ?
                    """, Long.class, owner, key)).isEqualTo(1L);
                verify(publisher).publish(isA(OrderCreatedEvent.class));
                verifyNoMoreInteractions(publisher);
            } finally {
                allowCommit.countDown();
            }
        }
    }

    @Test
    void migratedSchemaEnforcesEventAndTradeKeysAndExecutionForeignKey() {
        var order = createOrder();
        var eventId = UUID.randomUUID();
        var tradeId = UUID.randomUUID();
        jdbc.update("INSERT INTO processed_events (id) VALUES (?)", eventId);
        assertSqlState("23505", () -> jdbc.update("INSERT INTO processed_events (id) VALUES (?)", eventId));

        var insertExecution = """
            INSERT INTO order_executions (trade_id, order_id, execution_price, execution_quantity)
            VALUES (?, ?, 12.50, 2)
            """;
        assertSqlState("23503", () -> jdbc.update(insertExecution, tradeId, UUID.randomUUID()));
        jdbc.update(insertExecution, tradeId, order.getId());
        assertSqlState("23505", () -> jdbc.update(insertExecution, tradeId, order.getId()));
    }

    @Test
    void httpRetryReusesOrderAndConflictingPayloadReturns409() throws Exception {
        var owner = UUID.randomUUID();
        var portfolio = UUID.randomUUID();
        var key = UUID.randomUUID();
        createOverHttp(owner, portfolio, key, 2).andExpect(status().isOk());
        var order = orders.findByUserIdAndIdempotencyKey(owner, key).orElseThrow();

        createOverHttp(owner, portfolio, key, 2)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(order.getId().toString()));
        createOverHttp(owner, portfolio, key, 3).andExpect(status().isConflict());
        verify(publisher).publish(isA(OrderCreatedEvent.class));
        verifyNoMoreInteractions(publisher);
        assertThat(storedOrder(order.getId()).getQuantity()).isEqualTo(BigInteger.TWO);

        var otherOwner = UUID.randomUUID();
        createOverHttp(otherOwner, portfolio, key, 3).andExpect(status().isOk());
        var otherOrder = orders.findByUserIdAndIdempotencyKey(otherOwner, key).orElseThrow();
        assertThat(otherOrder.getId()).isNotEqualTo(order.getId());
        assertThat(otherOrder.getQuantity()).isEqualTo(BigInteger.valueOf(3));
    }

    @Test
    void httpSearchFiltersPersistedOrdersByAuthenticatedOwner() throws Exception {
        var ownOrder = createOrder();
        var foreignOrder = createOrder();
        var trader = jwt().jwt(token -> token.subject(ownOrder.getUserId().toString()))
            .authorities(new SimpleGrantedAuthority("ROLE_TRADER"));

        mvc.perform(get("/api/orders").with(trader).param("asset", "AAPL")
                .param("userId", foreignOrder.getUserId().toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].id").value(ownOrder.getId().toString()));
        mvc.perform(get("/api/orders").with(trader).param("orderId", foreignOrder.getId().toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void httpLookupReturnsOwnedOrderAndUsesSameNotFoundResponseForOtherOrders() throws Exception {
        var ownOrder = approveOrder();
        var foreignOrder = createOrder();
        var trader = jwt().jwt(token -> token.subject(ownOrder.getUserId().toString()))
            .authorities(new SimpleGrantedAuthority("ROLE_TRADER"));

        mvc.perform(get("/api/orders/{orderId}", ownOrder.getId()).with(trader))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(ownOrder.getId().toString()))
            .andExpect(jsonPath("$.userId").value(ownOrder.getUserId().toString()))
            .andExpect(jsonPath("$.state").value(PENDING_EXECUTION.name()));
        mvc.perform(get("/api/orders/{orderId}", foreignOrder.getId()).with(trader))
            .andExpect(status().isNotFound())
            .andExpect(content().string("Order was not found"));
        mvc.perform(get("/api/orders/{orderId}", UUID.randomUUID()).with(trader))
            .andExpect(status().isNotFound())
            .andExpect(content().string("Order was not found"));
    }

    @Test
    void redeliveriesKeepOneExecutionAndConflictingTradeDoesNotRegister() {
        var order = approveOrder();
        var event = executionFor(order);
        events.processOrderExecutedEvent(event);
        var executed = storedOrder(order.getId());

        events.processOrderExecutedEvent(event);
        var repeated = new OrderExecutedEvent(UUID.randomUUID(), event.trade());
        events.processOrderExecutedEvent(repeated);
        assertThat(storedOrder(order.getId()).getVersion()).isEqualTo(executed.getVersion());
        assertThat(processedEvents.existsById(event.eventId())).isTrue();
        assertThat(processedEvents.existsById(repeated.eventId())).isTrue();
        assertThat(executions.findById(event.trade().tradeId())).isPresent();

        var conflict = executionFor(order);
        assertThatThrownBy(() -> events.processOrderExecutedEvent(conflict))
            .isInstanceOf(IdempotencyConflictException.class);
        assertThat(processedEvents.existsById(conflict.eventId())).isFalse();
        assertThat(executions.existsById(conflict.trade().tradeId())).isFalse();
        assertThat(storedOrder(order.getId()).getState()).isEqualTo(EXECUTED);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM order_executions WHERE order_id = ?",
            Long.class, order.getId())).isEqualTo(1L);
    }

    @Test
    void concurrentApprovalAndRejectionCommitOnlyOneDecision() throws Exception {
        var order = createOrder();
        var approval = new OrderApprovedEvent(UUID.randomUUID(), OrderDto.of(order));
        var rejection = new OrderRejectedEvent(UUID.randomUUID(), order.getId(), order.getUserId(), INSUFFICIENT_CASH);
        var start = new CyclicBarrier(2);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var approved = workers.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return catchThrowable(() -> events.processOrderApprovedEvent(approval));
            });
            var rejected = workers.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return catchThrowable(() -> events.processOrderRejectedEvent(rejection));
            });

            var approvalFailure = approved.get(15, TimeUnit.SECONDS);
            var rejectionFailure = rejected.get(15, TimeUnit.SECONDS);
            assertThat(storedOrder(order.getId()).getVersion()).isEqualTo(order.getVersion() + 1);
            if (approvalFailure == null) {
                assertThat(rejectionFailure).isInstanceOf(IllegalStateException.class);
                assertThat(storedOrder(order.getId()).getState()).isEqualTo(PENDING_EXECUTION);
                assertThat(storedOrder(order.getId()).getRejectionReason()).isNull();
                assertThat(processedEvents.existsById(approval.eventId())).isTrue();
                assertThat(processedEvents.existsById(rejection.eventId())).isFalse();
            } else {
                assertThat(approvalFailure).isInstanceOf(IllegalStateException.class);
                assertThat(rejectionFailure).isNull();
                assertThat(storedOrder(order.getId()).getState()).isEqualTo(REJECTED);
                assertThat(storedOrder(order.getId()).getRejectionReason()).isEqualTo(INSUFFICIENT_CASH);
                assertThat(processedEvents.existsById(approval.eventId())).isFalse();
                assertThat(processedEvents.existsById(rejection.eventId())).isTrue();
            }
        }
    }

    @Test
    void databaseFailureRollsBackExecutionAndEventRegistrationAndAllowsRetry() {
        var order = approveOrder();
        var event = executionFor(order);
        // Fail the order UPDATE at flush, after both native INSERTs have run.
        jdbc.execute("""
            ALTER TABLE orders ADD CONSTRAINT test_fail_order_execution
            CHECK (id <> '%s' OR state <> 'EXECUTED')
            """.formatted(order.getId()));
        try {
            assertSqlState("23514", () -> events.processOrderExecutedEvent(event));
            assertThat(storedOrder(order.getId()).getState()).isEqualTo(PENDING_EXECUTION);
            assertThat(executions.existsById(event.trade().tradeId())).isFalse();
            assertThat(processedEvents.existsById(event.eventId())).isFalse();
        } finally {
            jdbc.execute("ALTER TABLE orders DROP CONSTRAINT test_fail_order_execution");
        }

        events.processOrderExecutedEvent(event);
        assertThat(storedOrder(order.getId()).getState()).isEqualTo(EXECUTED);
        assertThat(executions.existsById(event.trade().tradeId())).isTrue();
        assertThat(processedEvents.existsById(event.eventId())).isTrue();
    }

    private ResultActions createOverHttp(UUID owner, UUID portfolio, UUID key, int quantity) throws Exception {
        return mvc.perform(post("/api/orders/create")
            .with(jwt().jwt(token -> token.subject(owner.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_TRADER")))
            .header("Idempotency-Key", key.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"portfolioId":"%s","quantity":%d,"asset":"AAPL","side":"BUY","type":"MARKET"}
                """.formatted(portfolio, quantity)));
    }

    private Order createOrder() {
        var request = new CreateOrderRequest(UUID.randomUUID(), BigInteger.TWO, "AAPL",
            OrderSide.BUY, OrderType.MARKET);
        return storedOrder(orderService.createOrder(UUID.randomUUID(), UUID.randomUUID(), request).id());
    }

    private Order approveOrder() {
        var order = createOrder();
        events.processOrderApprovedEvent(new OrderApprovedEvent(UUID.randomUUID(), OrderDto.of(order)));
        return storedOrder(order.getId());
    }

    private Order storedOrder(UUID orderId) {
        return orders.findById(orderId).orElseThrow();
    }

    private OrderExecutedEvent executionFor(Order order) {
        var trade = new Trade(UUID.randomUUID(), order.getId(), order.getUserId(), order.getPortfolioId(),
            order.getAsset(), order.getSide(), order.getQuantity(), order.getQuantity(), new BigDecimal("12.50"));
        return new OrderExecutedEvent(UUID.randomUUID(), trade);
    }

    private void assertSqlState(String sqlState, ThrowingCallable action) {
        assertThatThrownBy(action).rootCause().isInstanceOfSatisfying(SQLException.class,
            failure -> assertThat(failure.getSQLState()).isEqualTo(sqlState));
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
