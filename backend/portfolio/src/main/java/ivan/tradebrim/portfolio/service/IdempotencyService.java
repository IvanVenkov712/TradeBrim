package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.messaging.event.Event;
import ivan.tradebrim.portfolio.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tracks event IDs in the portfolio database to detect redelivery.
 */
@Service
@RequiredArgsConstructor
public class IdempotencyService {
    private final ProcessedEventRepository processedEventRepository;

    /**
     * Claims the event ID using a conflict-safe insert. Call within the transaction that
     * applies the event so the claim rolls back on processing failure.
     *
     * @param event the event whose ID will be registered
     * @return whether the event ID was inserted
     */
    @Transactional
    public boolean registerEvent(Event event) {
        int result = processedEventRepository.insertIfNotExists(event.eventId());
        return result == 1;
    }
}
