package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.repository.ApprovedOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ApprovedOrderService {
    private final ApprovedOrderRepository approvedOrderRepository;

}
