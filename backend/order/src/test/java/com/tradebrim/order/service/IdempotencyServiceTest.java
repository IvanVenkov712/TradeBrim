package com.tradebrim.order.service;

import com.tradebrim.order.messaging.event.OrderRejectedEvent;
import com.tradebrim.order.repository.ProcessedEventRepository;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static com.tradebrim.order.enums.OrderRejectionReason.INSUFFICIENT_CASH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {
    @Mock
    private ProcessedEventRepository processedEvents;

    @ParameterizedTest
    @CsvSource({"1, true", "0, false"})
    void reportsWhetherEventIdWasInserted(int insertedRows, boolean registered) {
        var service = new IdempotencyService(processedEvents);
        var event = new OrderRejectedEvent(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), INSUFFICIENT_CASH);
        when(processedEvents.insertIfNotExists(event.eventId())).thenReturn(insertedRows);

        assertThat(service.registerEvent(event)).isEqualTo(registered);

        verify(processedEvents).insertIfNotExists(event.eventId());
    }
}
