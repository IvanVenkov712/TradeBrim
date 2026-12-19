package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.domain.Portfolio;
import ivan.tradebrim.portfolio.dto.PortfolioCreateRequest;
import ivan.tradebrim.portfolio.dto.PortfolioResponse;
import ivan.tradebrim.portfolio.exception.PortfolioAlreadyExistsException;
import ivan.tradebrim.portfolio.repository.PortfolioRepository;
import ivan.tradebrim.portfolio.repository.PositionRepository;
import ivan.tradebrim.portfolio.util.ConstraintValidationUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PortfolioService {
    private final PortfolioRepository portfolioRepository;
    private final PositionRepository positionRepository;

    public PortfolioResponse createPortfolio(
        UUID userId,
        PortfolioCreateRequest request
    ) {
        Portfolio portfolio = new Portfolio(
            userId,
            request.name(),
            request.initialCash()
        );
        try {
            portfolioRepository.save(portfolio);
        } catch (DataIntegrityViolationException e) {
            String constraintName = ConstraintValidationUtil.getConstraintName(e);
            if ("uk_name_user_id".equals(constraintName)) {
                throw new PortfolioAlreadyExistsException("Portfolio name must be unique for the user");
            } else {
                throw e;
            }
        }
        return PortfolioResponse.of(portfolio);
    }

}
