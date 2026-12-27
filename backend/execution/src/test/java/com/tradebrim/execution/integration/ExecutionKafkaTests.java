package com.tradebrim.execution.integration;

import com.tradebrim.execution.TestcontainersConfiguration;
import com.tradebrim.execution.config.properties.KafkaProperties;
import com.tradebrim.execution.dto.Order;
import com.tradebrim.execution.dto.TradeDto;
import com.tradebrim.execution.enums.OrderSide;
import com.tradebrim.execution.enums.OrderState;
import com.tradebrim.execution.enums.OrderType;
import com.tradebrim.execution.exception.PriceNotFoundException;
import com.tradebrim.execution.messaging.event.MarketPriceUpdatedEvent;
import com.tradebrim.execution.messaging.event.OrderApprovedEvent;
import com.tradebrim.execution.messaging.event.OrderExecutedEvent;
import org.apache.commons.lang3.NotImplementedException;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.RetryListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, ExecutionKafkaTests.KafkaTestConfiguration.class})
class ExecutionKafkaTests {
    private static final String MARKET_DATA = "market-data";
    private static final String ORDERS = "orders";
    private static final String ORDERS_DLT = "orders.execution.DLT";
    private static final String OBSERVER_GROUP = "execution-test-observer";
    private static final Duration WAIT = Duration.ofSeconds(30);
    private static final Instant PRICE_TIME = Instant.parse("2026-01-02T10:00:00Z");

    @Autowired
    private KafkaTemplate<String, Object> kafka;
    @Autowired
    private ConsumerFactory<String, Object> consumers;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private RetryObservations retryObservations;
    @Autowired
    private KafkaProperties kafkaProperties;

    @Test
    void priceUpdatesKeepTheLatestSourceTimestampWithoutExecutingOrders() throws Exception {
        String asset = newAsset();
        sendPrice(asset, "100.25", PRICE_TIME);
        awaitPrice(asset, "100.25");
        sendPrice(asset, "101.75", PRICE_TIME.plusSeconds(60));
        awaitPrice(asset, "101.75");

        sendPrice(asset, "98.00", PRICE_TIME.plusSeconds(30));
        sendPrice(asset, "99.00", PRICE_TIME.plusSeconds(60));
        // The listener processes this marker after both updates on the same partition.
        String marker = newAsset();
        sendPrice(marker, "1.00", PRICE_TIME);
        awaitPrice(marker, "1.00");

        assertThat(storedPrice(asset)).hasValueSatisfying(price -> assertThat(price).isEqualByComparingTo("101.75"));
        assertThat(jdbc.sql("""
            select count(*) from trades t join approved_orders o on o.id = t.order_id
            where o.asset in (:assets)
            """).param("assets", List.of(asset, marker)).query(Long.class).single()).isZero();
        assertThat(executionEvents()).noneMatch(trade -> List.of(asset, marker).contains(trade.asset()));
    }

    @ParameterizedTest
    @EnumSource(value = OrderSide.class, names = {"BUY", "SELL"})
    void executesMarketOrdersInFullAtTheLatestPrice(OrderSide side) throws Exception {
        String asset = newAsset();
        sendPrice(asset, "100.25", PRICE_TIME);
        awaitPrice(asset, "100.25");
        sendPrice(asset, "101.75", PRICE_TIME.plusSeconds(60));
        awaitPrice(asset, "101.75");

        assertExecution(approval(asset, side, OrderType.MARKET), "101.75");
    }

    @Test
    void executesAtAnOldAvailablePrice() throws Exception {
        String asset = newAsset();
        sendPrice(asset, "42.50", Instant.parse("2000-01-01T00:00:00Z"));
        awaitPrice(asset, "42.50");

        assertExecution(approval(asset, OrderSide.BUY, OrderType.MARKET), "42.50");
    }

    @Test
    void missingPriceExhaustsConfiguredRetriesBeforeDeadLetterWithoutExecution() throws Exception {
        OrderApprovedEvent approval = approval(newAsset(), OrderSide.BUY, OrderType.MARKET);
        assertFailedExecution(approval, 1, PriceNotFoundException.class);

        var attempts = retryObservations.failedDeliveries.stream()
            .filter(delivery -> delivery.eventId().equals(approval.eventId()))
            .toList();
        var backoff = kafkaProperties.errorHandling().backoff();
        // FixedBackOff counts retries after the initial delivery.
        var expectedAttempts = IntStream.rangeClosed(1, backoff.maxAttempts() + 1).boxed().toList();
        assertThat(attempts).extracting(FailedDelivery::number).containsExactlyElementsOf(expectedAttempts);
        long minimumDelayNanos = TimeUnit.MILLISECONDS.toNanos(
            backoff.intervalMs() - Math.min(10, backoff.intervalMs() / 10)
        );
        for (int index = 1; index < attempts.size(); index++) {
            FailedDelivery previous = attempts.get(index - 1);
            FailedDelivery current = attempts.get(index);
            assertThat(current.nanoTime() - previous.nanoTime())
                .as("backoff before delivery %s", current.number())
                .isGreaterThanOrEqualTo(minimumDelayNanos);
        }
    }

    @Test
    void unsupportedOrderTypeLeavesNoExecutionEvenWithAPrice() throws Exception {
        String asset = newAsset();
        sendPrice(asset, "101.75", PRICE_TIME);
        awaitPrice(asset, "101.75");

        assertFailedExecution(approval(asset, OrderSide.BUY, OrderType.LIMIT), 0, NotImplementedException.class);
    }

    private void assertExecution(OrderApprovedEvent approval, String expectedPrice) throws Exception {
        Order order = approval.order();
        sendApproval(approval);

        await().atMost(WAIT).untilAsserted(() -> assertThat(committedTrades(order.id())).hasSize(1));
        assertThat(processedEventCount(approval.eventId())).isEqualTo(1);
        TradeDto stored = committedTrades(order.id()).getFirst();
        assertThat(stored).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
            .isEqualTo(new TradeDto(
                stored.tradeId(), order.id(), order.userId(), order.portfolioId(), order.asset(), order.side(),
                order.quantity(), order.quantity(), new BigDecimal(expectedPrice)
            ));

        kafka.flush();
        assertThat(executionEvents()).filteredOn(trade -> trade.orderId().equals(order.id()))
            .singleElement().usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
            .isEqualTo(stored);
    }

    private void assertFailedExecution(
        OrderApprovedEvent approval, int sourcePartition, Class<? extends RuntimeException> error
    ) throws Exception {
        UUID orderId = approval.order().id();
        var partition = new TopicPartition(ORDERS_DLT, sourcePartition);
        try (var consumer = observer("dlt")) {
            consumer.assign(List.of(partition));
            consumer.seekToEnd(List.of(partition));
            consumer.position(partition, WAIT);
            var source = kafka.send(approval.topic(), sourcePartition, approval.key(), approval)
                .get(10, TimeUnit.SECONDS).getRecordMetadata();

            var records = KafkaTestUtils.getRecords(consumer, WAIT, 1);
            assertThat(records.records(partition)).singleElement().satisfies(record -> {
                assertThat(record.key()).isEqualTo(orderId.toString());
                assertThat(record.value()).isEqualTo(approval);
                assertThat(record.partition()).isEqualTo(source.partition());
                assertThat(new String(
                    record.headers().lastHeader(KafkaHeaders.DLT_ORIGINAL_TOPIC).value(), StandardCharsets.UTF_8
                )).isEqualTo(source.topic());
                assertThat(ByteBuffer.wrap(
                    record.headers().lastHeader(KafkaHeaders.DLT_ORIGINAL_PARTITION).value()
                ).getInt()).isEqualTo(source.partition());
                assertThat(ByteBuffer.wrap(
                    record.headers().lastHeader(KafkaHeaders.DLT_ORIGINAL_OFFSET).value()
                ).getLong()).isEqualTo(source.offset());
                var stackTrace = record.headers().lastHeader(KafkaHeaders.DLT_EXCEPTION_STACKTRACE);
                assertThat(stackTrace).isNotNull();
                assertThat(new String(stackTrace.value(), StandardCharsets.UTF_8)).contains(error.getName());
            });
        }

        assertThat(committedTrades(orderId)).isEmpty();
        assertThat(processedEventCount(approval.eventId())).isZero();
        assertThat(jdbc.sql("select count(*) from approved_orders where id = :id")
            .param("id", orderId).query(Long.class).single()).isZero();
        kafka.flush();
        assertThat(executionEvents()).noneMatch(trade -> trade.orderId().equals(orderId));
    }

    private List<TradeDto> executionEvents() {
        var partitions = List.of(new TopicPartition(ORDERS, 0), new TopicPartition(ORDERS, 1));
        List<ConsumerRecord<String, Object>> records = new ArrayList<>();
        try (var consumer = observer("orders")) {
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            var endOffsets = consumer.endOffsets(partitions, WAIT);
            // Read a bounded snapshot so the absence of an event does not depend on a quiet period.
            await().pollInSameThread().atMost(WAIT).until(() -> {
                consumer.poll(Duration.ofMillis(200)).forEach(records::add);
                return partitions.stream().allMatch(partition ->
                    consumer.position(partition, WAIT) >= endOffsets.get(partition));
            });
            return records.stream()
                .filter(record -> record.offset() < endOffsets.get(new TopicPartition(record.topic(), record.partition()))
                    && record.value() instanceof OrderExecutedEvent)
                .map(record -> {
                    var event = (OrderExecutedEvent) record.value();
                    assertThat(record.key()).isEqualTo(event.trade().orderId().toString());
                    return event.trade();
                })
                .toList();
        }
    }

    private Consumer<String, Object> observer(String clientId) {
        var properties = new Properties();
        properties.setProperty(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        return consumers.createConsumer(OBSERVER_GROUP, clientId, null, properties);
    }

    private List<TradeDto> committedTrades(UUID orderId) {
        return jdbc.sql("""
            select t.id, t.order_id, o.user_id, o.portfolio_id, o.asset, o.side,
                   o.quantity, t.execution_quantity, t.execution_price
            from trades t join approved_orders o on o.id = t.order_id
            where t.order_id = :orderId
            """).param("orderId", orderId).query((row, index) -> new TradeDto(
                row.getObject("id", UUID.class), row.getObject("order_id", UUID.class),
                row.getObject("user_id", UUID.class), row.getObject("portfolio_id", UUID.class),
                row.getString("asset"), OrderSide.valueOf(row.getString("side")),
                row.getBigDecimal("quantity").toBigIntegerExact(),
                row.getBigDecimal("execution_quantity").toBigIntegerExact(), row.getBigDecimal("execution_price")
            )).list();
    }

    private long processedEventCount(UUID eventId) {
        return jdbc.sql("select count(*) from processed_events where id = :id")
            .param("id", eventId).query(Long.class).single();
    }

    private Optional<BigDecimal> storedPrice(String asset) {
        return jdbc.sql("select price from latest_market_prices where asset = :asset")
            .param("asset", asset).query(BigDecimal.class).optional();
    }

    private void awaitPrice(String asset, String price) {
        await().atMost(WAIT).untilAsserted(() -> assertThat(storedPrice(asset))
            .hasValueSatisfying(stored -> assertThat(stored).isEqualByComparingTo(price)));
    }

    private void sendPrice(String asset, String price, Instant timestamp) throws Exception {
        kafka.send(MARKET_DATA, 0, asset, new MarketPriceUpdatedEvent(asset, new BigDecimal(price), timestamp))
            .get(10, TimeUnit.SECONDS);
    }

    private void sendApproval(OrderApprovedEvent approval) throws Exception {
        kafka.send(approval.topic(), approval.key(), approval).get(10, TimeUnit.SECONDS);
    }

    private OrderApprovedEvent approval(String asset, OrderSide side, OrderType type) {
        return new OrderApprovedEvent(UUID.randomUUID(), new Order(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), BigInteger.valueOf(7),
            asset, side, type, OrderState.PENDING_EXECUTION
        ));
    }

    private String newAsset() {
        return "stage1-" + UUID.randomUUID();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class KafkaTestConfiguration {
        @Bean
        KafkaAdmin.NewTopics executionTopics() {
            return new KafkaAdmin.NewTopics(
                new NewTopic(MARKET_DATA, 1, (short) 1),
                new NewTopic(ORDERS, 2, (short) 1),
                new NewTopic(ORDERS_DLT, 2, (short) 1)
            );
        }

        @Bean
        RetryObservations retryObservations(DefaultErrorHandler errorHandler) {
            var observations = new RetryObservations();
            errorHandler.setRetryListeners(observations);
            return observations;
        }
    }

    private static class RetryObservations implements RetryListener {
        private final List<FailedDelivery> failedDeliveries = new CopyOnWriteArrayList<>();

        @Override
        public void failedDelivery(ConsumerRecord<?, ?> record, Exception exception, int attempt) {
            if (record.value() instanceof OrderApprovedEvent approval) {
                failedDeliveries.add(new FailedDelivery(approval.eventId(), attempt, System.nanoTime()));
            }
        }
    }

    private record FailedDelivery(UUID eventId, int number, long nanoTime) {
    }
}
