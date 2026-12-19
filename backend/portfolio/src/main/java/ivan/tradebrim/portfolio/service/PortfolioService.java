package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.repository.PortfolioRepository;
import ivan.tradebrim.portfolio.repository.PositionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PortfolioService {
    private final PortfolioRepository portfolioRepository;
    private final PositionRepository positionRepository;



}
