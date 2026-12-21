package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.messaging.event.Event;
import ivan.tradebrim.portfolio.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class IdempotencyService {
    private final ProcessedEventRepository processedEventRepository;

    @Transactional
    public boolean registerEvent(Event event) {
        int result = processedEventRepository.insertIfNotExists(event.eventId());
        return result == 1;
    }
}
