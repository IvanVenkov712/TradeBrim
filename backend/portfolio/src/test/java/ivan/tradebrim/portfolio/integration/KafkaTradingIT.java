package ivan.tradebrim.portfolio.integration;

import ivan.tradebrim.portfolio.domain.Portfolio;
import ivan.tradebrim.portfolio.dto.Order;
import ivan.tradebrim.portfolio.dto.PriceRecord;
import ivan.tradebrim.portfolio.dto.Trade;
import ivan.tradebrim.portfolio.enums.OrderDecision;
import ivan.tradebrim.portfolio.enums.OrderRejectionReason;
import ivan.tradebrim.portfolio.enums.OrderSide;
import ivan.tradebrim.portfolio.enums.OrderState;
import ivan.tradebrim.portfolio.enums.OrderType;
import ivan.tradebrim.portfolio.messaging.event.OrderApprovedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderCreatedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderExecutedEvent;
import ivan.tradebrim.portfolio.messaging.event.OrderRejectedEvent;
import ivan.tradebrim.portfolio.messaging.event.PriceUpdatedEvent;
import ivan.tradebrim.portfolio.repository.AppliedTradeRepository;
import ivan.tradebrim.portfolio.repository.MarketPriceRepository;
import ivan.tradebrim.portfolio.repository.PortfolioRepository;
import ivan.tradebrim.portfolio.repository.PositionRepository;
import ivan.tradebrim.portfolio.repository.ProcessedOrderRepository;
import ivan.tradebrim.portfolio.service.PricesService;
import ivan.tradebrim.portfolio.support.TestcontainersConfiguration;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.ListConsumerGroupOffsetsSpec;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.JacksonMapperUtils;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@MockitoBean(types = {RSAPublicKey.class, JwtDecoder.class})
class KafkaTradingIT {
    private static final String ORDERS = "orders";
    private static final String MARKET_DATA = "market-data";
    private static final String MARKET_DATA_GROUP = "portfolio-service-market-data";
    private static final Duration WAIT = Duration.ofSeconds(30);
    private static final LocalDateTime PRICE_TIME = LocalDateTime.of(2026, 1, 1, 0, 0);

    private final String asset = "ASSET-" + UUID.randomUUID();

    @Autowired
    private KafkaTemplate<String, Object> kafka;
    @Autowired
    private ConsumerFactory<String, Object> consumers;
    @Autowired
    private KafkaAdmin kafkaAdmin;
    @Autowired
    private PortfolioRepository portfolios;
    @Autowired
    private PositionRepository positions;
    @Autowired
    private ProcessedOrderRepository processedOrders;
    @Autowired
    private AppliedTradeRepository appliedTrades;
    @Autowired
    private MarketPriceRepository marketPrices;
    @Autowired
    private PricesService prices;

    @Test
    void publishesApprovedOrderAndPersistsCashReservation() throws Exception {
        var portfolio = createPortfolio("30.00");
        var order = buyOrder(portfolio);
        seedMarketPrice();

        sendOrderEvent(new OrderCreatedEvent(UUID.randomUUID(), order));

        var approved = readDecision(order.id(), OrderApprovedEvent.class);
        assertThat(approved.order()).isEqualTo(order);
        await().atMost(WAIT).untilAsserted(() -> {
            var storedOrder = processedOrders.findById(order.id()).orElseThrow(AssertionError::new);
            assertThat(storedOrder.getDecision()).isEqualTo(OrderDecision.APPROVED);
            assertThat(storedOrder.getReservedCash()).isEqualByComparingTo("26.25");
            assertCash(portfolio, "30.00", "26.25");
        });
    }

    @Test
    void publishesRejectedOrderAndPersistsDecisionWithoutReservingCash() throws Exception {
        var portfolio = createPortfolio("26.24");
        var order = buyOrder(portfolio);
        seedMarketPrice();

        sendOrderEvent(new OrderCreatedEvent(UUID.randomUUID(), order));

        var rejected = readDecision(order.id(), OrderRejectedEvent.class);
        assertThat(rejected.orderId()).isEqualTo(order.id());
        assertThat(rejected.rejectionReason()).isEqualTo(OrderRejectionReason.INSUFFICIENT_CASH);
        await().atMost(WAIT).untilAsserted(() -> {
            var storedOrder = processedOrders.findById(order.id()).orElseThrow(AssertionError::new);
            assertThat(storedOrder.getDecision()).isEqualTo(OrderDecision.REJECTED);
            assertThat(storedOrder.getReservedCash()).isZero();
            assertCash(portfolio, "26.24", "0");
        });
    }

    @Test
    void settlesExecutedOrderReceivedFromKafka() throws Exception {
        var portfolio = createPortfolio("30.00");
        var order = buyOrder(portfolio);
        seedMarketPrice();
        sendOrderEvent(new OrderCreatedEvent(UUID.randomUUID(), order));
        await().atMost(WAIT).untilAsserted(() ->
            assertThat(processedOrders.findById(order.id()).map(stored -> stored.getDecision()))
                .contains(OrderDecision.APPROVED));

        var trade = new Trade(UUID.randomUUID(), order.id(), order.userId(), order.portfolioId(), order.asset(),
            order.side(), order.quantity(), order.quantity(), new BigDecimal("14.00"));
        sendOrderEvent(new OrderExecutedEvent(UUID.randomUUID(), trade));

        await().atMost(WAIT).untilAsserted(() -> {
            assertThat(appliedTrades.existsById(trade.tradeId())).isTrue();
            assertThat(processedOrders.findById(order.id()).orElseThrow().isExecuted()).isTrue();
            assertCash(portfolio, "2.00", "0");
            var position = positions.findByPortfolio_IdAndAsset(portfolio.getId(), asset).orElseThrow();
            assertThat(position.getQuantity()).isEqualTo(BigInteger.TWO);
        });
    }

    @Test
    void olderMarketUpdateCannotOverwriteNewerPrice() throws Exception {
        var newer = new PriceUpdatedEvent(asset, new BigDecimal("14.00"), PRICE_TIME.plusNanos(2));
        var older = new PriceUpdatedEvent(asset, new BigDecimal("12.50"), PRICE_TIME.plusNanos(1));
        var json = JacksonMapperUtils.enhancedJsonMapper();
        kafka.send(MARKET_DATA, asset, json.writeValueAsBytes(newer)).get(15, TimeUnit.SECONDS);
        await().atMost(WAIT).untilAsserted(() -> assertStoredPrice(newer.price()));

        var sent = kafka.send(MARKET_DATA, asset, json.writeValueAsBytes(older)).get(15, TimeUnit.SECONDS);
        var metadata = sent.getRecordMetadata();
        var partition = new TopicPartition(metadata.topic(), metadata.partition());
        var offsetsRequest = new ListConsumerGroupOffsetsSpec().topicPartitions(List.of(partition));
        try (var admin = Admin.create(kafkaAdmin.getConfigurationProperties())) {
            await().atMost(WAIT).untilAsserted(() -> {
                var offsets = admin.listConsumerGroupOffsets(Map.of(MARKET_DATA_GROUP, offsetsRequest))
                    .partitionsToOffsetAndMetadata(MARKET_DATA_GROUP).get(5, TimeUnit.SECONDS);
                assertThat(offsets.get(partition)).isNotNull();
                assertThat(offsets.get(partition).offset()).isGreaterThan(metadata.offset());
            });
        }

        assertStoredPrice(newer.price());
    }

    private Portfolio createPortfolio(String cash) {
        return portfolios.save(new Portfolio(UUID.randomUUID(), "Trading", new BigDecimal(cash)));
    }

    private Order buyOrder(Portfolio portfolio) {
        return new Order(UUID.randomUUID(), portfolio.getUserId(), portfolio.getId(), BigInteger.TWO,
            asset, OrderSide.BUY, OrderType.MARKET, OrderState.PENDING_APPROVEMENT);
    }

    private void seedMarketPrice() {
        prices.updatePrice(new PriceRecord(asset, new BigDecimal("12.50"), PRICE_TIME));
    }

    private void sendOrderEvent(OrderEvent event) throws Exception {
        kafka.send(event.topic(), event.key(), event).get(15, TimeUnit.SECONDS);
    }

    private <T extends OrderEvent> T readDecision(UUID orderId, Class<T> eventType) {
        try (var consumer = consumers.createConsumer("portfolio-test-" + UUID.randomUUID(), "decisions")) {
            consumer.subscribe(List.of(ORDERS));
            return await().pollInSameThread().atMost(WAIT).until(() -> {
                var records = consumer.poll(Duration.ofMillis(250));
                return StreamSupport.stream(records.spliterator(), false)
                    .filter(record -> orderId.toString().equals(record.key()))
                    .map(ConsumerRecord::value)
                    .filter(eventType::isInstance)
                    .map(eventType::cast)
                    .findFirst();
            }, Optional::isPresent).orElseThrow();
        }
    }

    private void assertCash(Portfolio portfolio, String cash, String reservedCash) {
        var stored = portfolios.findById(portfolio.getId()).orElseThrow();
        assertThat(stored.getCash()).isEqualByComparingTo(cash);
        assertThat(stored.getReservedCash()).isEqualByComparingTo(reservedCash);
    }

    private void assertStoredPrice(BigDecimal expectedPrice) {
        assertThat(marketPrices.findPrice(asset)).hasValueSatisfying(price ->
            assertThat(price).isEqualByComparingTo(expectedPrice));
    }
}
