package ivan.tradebrim.portfolio.repository;

import ivan.tradebrim.portfolio.support.PostgresTestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(showSql = false)
@Import(PostgresTestcontainersConfiguration.class)
class ProcessedEventRepositoryIT {
    @Autowired
    private ProcessedEventRepository events;

    @Test
    void ignoresDuplicateEventAndCanInsertAnotherEventInTheSameTransaction() {
        var firstId = UUID.randomUUID();
        var secondId = UUID.randomUUID();

        assertThat(events.insertIfNotExists(firstId)).isEqualTo(1);
        assertThat(events.insertIfNotExists(firstId)).isZero();
        assertThat(events.insertIfNotExists(secondId)).isEqualTo(1);

        assertThat(events.findAllById(List.of(firstId, secondId)))
            .extracting(event -> event.getId())
            .containsExactlyInAnyOrder(firstId, secondId);
    }
}
