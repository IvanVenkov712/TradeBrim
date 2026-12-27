package com.tradebrim.order.integration;

import com.tradebrim.order.domain.Order;
import com.tradebrim.order.dto.OrderDto;
import com.tradebrim.order.enums.OrderRejectionReason;
import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.enums.OrderType;
import com.tradebrim.order.messaging.publisher.EventPublisher;
import com.tradebrim.order.repository.OrderRepository;
import com.tradebrim.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigInteger;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

@DataJpaTest(properties = {
    "spring.liquibase.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Import({OrderStateTransitionIT.PostgresConfiguration.class, OrderService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderStateTransitionIT {
    @Autowired
    private OrderRepository orders;
    @Autowired
    private OrderService orderService;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @MockitoBean
    private EventPublisher eventPublisher;

    @Test
    void rejectionCannotOverwriteApprovalWhenOrderWasAlreadyLoaded() {
        var orderId = createPendingOrder();
        var rejectionTransaction = new TransactionTemplate(transactionManager);
        var approvalTransaction = new TransactionTemplate(transactionManager);
        approvalTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        var rejectionFailure = catchThrowable(() -> rejectionTransaction.executeWithoutResult(rejection -> {
            var loadedOrder = orders.findById(orderId).orElseThrow();
            assertThat(loadedOrder.getState()).isEqualTo(OrderState.PENDING_APPROVAL);

            var approval = OrderDto.of(loadedOrder);
            approvalTransaction.executeWithoutResult(transaction -> orderService.approveOrder(approval));

            orderService.rejectOrder(orderId, OrderRejectionReason.INSUFFICIENT_CASH);
        }));

        var storedOrder = orders.findById(orderId).orElseThrow();
        assertThat(storedOrder.getState()).isEqualTo(OrderState.PENDING_EXECUTION);
        assertThat(storedOrder.getRejectionReason()).isNull();
        assertThat(rejectionFailure).isInstanceOf(OptimisticLockingFailureException.class);
    }

    private UUID createPendingOrder() {
        var order = new Order(
            UUID.randomUUID(), UUID.randomUUID(), BigInteger.ONE, "AAPL",
            OrderSide.BUY, OrderType.MARKET, OrderState.PENDING_APPROVAL
        );
        order.setIdempotencyKey(UUID.randomUUID());
        return orders.save(order).getId();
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
