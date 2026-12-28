package com.tradebrim.order.integration;

import com.tradebrim.order.TestcontainersConfiguration;
import com.tradebrim.order.domain.Order;
import com.tradebrim.order.dto.CreateOrderRequest;
import com.tradebrim.order.dto.OrderDto;
import com.tradebrim.order.dto.Trade;
import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderType;
import com.tradebrim.order.messaging.event.OrderApprovedEvent;
import com.tradebrim.order.messaging.event.OrderCreatedEvent;
import com.tradebrim.order.messaging.event.OrderEvent;
import com.tradebrim.order.messaging.event.OrderExecutedEvent;
import com.tradebrim.order.messaging.event.OrderRejectedEvent;
import com.tradebrim.order.repository.OrderExecutionRepository;
import com.tradebrim.order.repository.OrderRepository;
import com.tradebrim.order.repository.ProcessedEventRepository;
import com.tradebrim.order.service.OrderEventService;
import com.tradebrim.order.service.OrderService;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.tradebrim.order.enums.OrderRejectionReason.INSUFFICIENT_CASH;
import static com.tradebrim.order.enums.OrderState.EXECUTED;
import static com.tradebrim.order.enums.OrderState.PENDING_APPROVAL;
import static com.tradebrim.order.enums.OrderState.PENDING_EXECUTION;
import static com.tradebrim.order.enums.OrderState.REJECTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@MockitoBean(types = {RSAPublicKey.class, JwtDecoder.class})
class OrderKafkaIT {
    private static final String ORDERS = "orders";
    private static final String ORDERS_DLT = "orders.order.DLT";
    private static final Duration WAIT = Duration.ofSeconds(30);
    private static final Duration KAFKA_TIMEOUT = Duration.ofSeconds(5);

    @Autowired
    private MockMvc mvc;
    @Autowired
    private KafkaTemplate<String, Object> kafka;
    @Autowired
    private ConsumerFactory<String, Object> consumers;
    @Autowired
    private KafkaAdmin kafkaAdmin;
    @Autowired
    private DefaultErrorHandler kafkaErrorHandler;
    @Value("${app.kafka.error-handling.backoff.max-attempts}")
    private int maxRetries;
    @Autowired
    private OrderService orderService;
    @Autowired
    private OrderEventService orderEvents;
    @Autowired
    private OrderRepository orders;
    @Autowired
    private OrderExecutionRepository executions;
    @Autowired
    private ProcessedEventRepository processedEvents;

    @Test
    void processesApprovalFromKafka() throws Exception {
        var order = createPendingOrder();
        var approval = new OrderApprovedEvent(UUID.randomUUID(), OrderDto.of(order));

        send(approval);

        await().atMost(WAIT).untilAsserted(() -> {
            var stored = storedOrder(order.getId());
            assertThat(stored.getState()).isEqualTo(PENDING_EXECUTION);
            assertThat(stored.getRejectionReason()).isNull();
            assertThat(processedEvents.existsById(approval.eventId())).isTrue();
        });
    }

    @Test
    void processesRejectionFromKafka() throws Exception {
        var order = createPendingOrder();
        var rejection = new OrderRejectedEvent(UUID.randomUUID(), order.getId(), INSUFFICIENT_CASH);

        send(rejection);

        await().atMost(WAIT).untilAsserted(() -> {
            var stored = storedOrder(order.getId());
            assertThat(stored.getState()).isEqualTo(REJECTED);
            assertThat(stored.getRejectionReason()).isEqualTo(INSUFFICIENT_CASH);
            assertThat(processedEvents.existsById(rejection.eventId())).isTrue();
        });
    }

    @Test
    void processesFullExecutionFromKafkaAfterApproval() throws Exception {
        var order = createPendingOrder();
        var approval = new OrderApprovedEvent(UUID.randomUUID(), OrderDto.of(order));
        send(approval);
        await().atMost(WAIT).untilAsserted(() -> {
            assertThat(storedOrder(order.getId()).getState()).isEqualTo(PENDING_EXECUTION);
            assertThat(processedEvents.existsById(approval.eventId())).isTrue();
        });

        var execution = executionFor(order);
        var trade = execution.trade();
        send(execution);

        await().atMost(WAIT).untilAsserted(() -> {
            assertThat(storedOrder(order.getId()).getState()).isEqualTo(EXECUTED);
            assertThat(processedEvents.existsById(execution.eventId())).isTrue();
            assertThat(executions.findById(trade.tradeId())).hasValueSatisfying(stored -> {
                assertThat(stored.getOrder().getId()).isEqualTo(order.getId());
                assertThat(stored.getExecutionPrice()).isEqualByComparingTo(trade.executionPrice());
                assertThat(stored.getExecutionQuantity()).isEqualTo(trade.executionQuantity());
            });
        });
    }

    @Test
    void retriesPrematureExecutionAfterApproval() throws Exception {
        var order = createPendingOrder();
        var execution = executionFor(order);
        var approval = new OrderApprovedEvent(UUID.randomUUID(), OrderDto.of(order));
        var approvedAfterFailure = new CompletableFuture<Void>();

        kafkaErrorHandler.setRetryListeners((record, failure, attempt) -> {
            if (execution.equals(record.value()) && attempt == 1) {
                try {
                    // The Kafka listener has rolled back. Approve before it retries the same record.
                    orderEvents.processOrderApprovedEvent(approval);
                    approvedAfterFailure.complete(null);
                } catch (RuntimeException e) {
                    approvedAfterFailure.completeExceptionally(e);
                }
            }
        });
        try {
            send(execution);
            approvedAfterFailure.get(WAIT.toSeconds(), TimeUnit.SECONDS);
            await().atMost(WAIT).untilAsserted(() -> {
                assertThat(storedOrder(order.getId()).getState()).isEqualTo(EXECUTED);
                assertThat(processedEvents.existsById(execution.eventId())).isTrue();
                assertThat(executions.existsById(execution.trade().tradeId())).isTrue();
            });
        } finally {
            kafkaErrorHandler.setRetryListeners();
        }
    }

    @Test
    void sendsPersistentlyPrematureExecutionToDltAfterRetries() throws Exception {
        var order = createPendingOrder();
        var execution = executionFor(order);
        var failedDeliveries = new AtomicInteger();
        kafkaAdmin.createOrModifyTopics(new NewTopic(ORDERS_DLT, 1, (short) 1));
        kafkaErrorHandler.setRetryListeners((record, failure, attempt) -> {
            if (execution.equals(record.value())) {
                failedDeliveries.incrementAndGet();
            }
        });
        try (var consumer = consumers.createConsumer("order-test-" + UUID.randomUUID(), "dlt")) {
            var partition = new TopicPartition(ORDERS_DLT, 0);
            consumer.assign(List.of(partition));
            consumer.seekToEnd(List.of(partition));
            consumer.position(partition, KAFKA_TIMEOUT);

            var original = send(execution);
            var deadLetter = KafkaTestUtils.getSingleRecord(consumer, ORDERS_DLT, WAIT);

            assertThat(failedDeliveries.get()).isEqualTo(maxRetries + 1);
            assertThat(deadLetter.key()).isEqualTo(execution.key());
            assertThat(deadLetter.value()).isEqualTo(execution);
            assertThat(ByteBuffer.wrap(deadLetter.headers().lastHeader(KafkaHeaders.DLT_ORIGINAL_OFFSET).value())
                .getLong()).isEqualTo(original.offset());
            assertThat(storedOrder(order.getId()).getState()).isEqualTo(PENDING_APPROVAL);
            assertThat(processedEvents.existsById(execution.eventId())).isFalse();
            assertThat(executions.existsById(execution.trade().tradeId())).isFalse();
        } finally {
            kafkaErrorHandler.setRetryListeners();
        }
    }

    @Test
    void publishesOrderCreatedOnceAcrossEquivalentHttpRequests() throws Exception {
        var owner = UUID.randomUUID();
        var portfolio = UUID.randomUUID();
        var key = UUID.randomUUID();
        createOverHttp(owner, portfolio, key).andExpect(status().isOk());
        var order = orders.findByUserIdAndIdempotencyKey(owner, key).orElseThrow();
        assertThat(order.getState()).isEqualTo(PENDING_APPROVAL);
        kafka.flush();
        var initialRecords = createdRecordsFor(owner);
        assertThat(initialRecords).hasSize(1);
        var initial = initialRecords.getFirst();
        assertThat(initial.key()).isEqualTo(order.getId().toString());
        assertThat(initial.value()).isInstanceOfSatisfying(OrderCreatedEvent.class, event -> {
            assertThat(event.eventId()).isNotNull();
            assertThat(event.order()).isEqualTo(OrderDto.of(order));
        });

        createOverHttp(owner, portfolio, key)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(order.getId().toString()));

        kafka.flush();
        assertThat(createdRecordsFor(owner)).singleElement().satisfies(record -> {
            assertThat(record.partition()).isEqualTo(initial.partition());
            assertThat(record.offset()).isEqualTo(initial.offset());
        });
    }

    private Order createPendingOrder() {
        var request = new CreateOrderRequest(UUID.randomUUID(), BigInteger.TWO, "AAPL",
            OrderSide.BUY, OrderType.MARKET);
        return storedOrder(orderService.createOrder(UUID.randomUUID(), UUID.randomUUID(), request).id());
    }

    private Order storedOrder(UUID orderId) {
        return orders.findById(orderId).orElseThrow();
    }

    private OrderExecutedEvent executionFor(Order order) {
        var trade = new Trade(UUID.randomUUID(), order.getId(), order.getUserId(), order.getPortfolioId(),
            order.getAsset(), order.getSide(), order.getQuantity(), order.getQuantity(), new BigDecimal("14.50"));
        return new OrderExecutedEvent(UUID.randomUUID(), trade);
    }

    private RecordMetadata send(OrderEvent event) throws Exception {
        return kafka.send(event.topic(), event.key(), event).get(15, TimeUnit.SECONDS).getRecordMetadata();
    }

    private ResultActions createOverHttp(UUID owner, UUID portfolio, UUID key) throws Exception {
        return mvc.perform(post("/api/orders/create")
            .with(jwt().jwt(token -> token.subject(owner.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_TRADER")))
            .header("Idempotency-Key", key.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"portfolioId":"%s","quantity":2,"asset":"AAPL","side":"BUY","type":"MARKET"}
                """.formatted(portfolio)));
    }

    private List<ConsumerRecord<String, Object>> createdRecordsFor(UUID owner) {
        var created = new ArrayList<ConsumerRecord<String, Object>>();
        try (var consumer = consumers.createConsumer("order-test-" + UUID.randomUUID(), "created")) {
            var partitions = consumer.partitionsFor(ORDERS, KAFKA_TIMEOUT).stream()
                .map(info -> new TopicPartition(info.topic(), info.partition()))
                .toList();
            assertThat(partitions).isNotEmpty();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            var ends = consumer.endOffsets(partitions, KAFKA_TIMEOUT);
            await().pollInSameThread().atMost(WAIT).until(() -> {
                for (var record : consumer.poll(Duration.ofMillis(250))) {
                    if (record.value() instanceof OrderCreatedEvent event && owner.equals(event.order().userId())) {
                        created.add(record);
                    }
                }
                return partitions.stream().allMatch(partition ->
                    consumer.position(partition, KAFKA_TIMEOUT) >= ends.get(partition));
            });
        }
        return created;
    }
}
