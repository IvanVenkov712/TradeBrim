package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.domain.Position;
import ivan.tradebrim.portfolio.dto.CreatePositionRequest;
import ivan.tradebrim.portfolio.dto.PositionResponse;
import ivan.tradebrim.portfolio.exception.PortfolioAlreadyExistsException;
import ivan.tradebrim.portfolio.exception.PortfolioNotFoundException;
import ivan.tradebrim.portfolio.exception.PositionAlreadyExistsException;
import ivan.tradebrim.portfolio.repository.PortfolioRepository;
import ivan.tradebrim.portfolio.repository.PositionRepository;
import ivan.tradebrim.portfolio.util.ConstraintValidationUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PositionService {
    private final PositionRepository positionRepository;
    private final PortfolioRepository portfolioRepository;

    @Transactional
    private PositionResponse createPosition(CreatePositionRequest create) {
        if (!portfolioRepository.existsById(create.portfolioId())) {
            throw new PortfolioNotFoundException("Portfolio does not exist");
        }
        Position position = new Position(
            portfolioRepository.getReferenceById(create.portfolioId()),
            create.asset(),
            create.quantity()
        );
        try {
            positionRepository.save(position);
        } catch (DataIntegrityViolationException e) {
            String constraintName = ConstraintValidationUtil.getConstraintName(e);
            if ("uk_position_portfolio_asset".equals(constraintName)) {
                throw new PositionAlreadyExistsException("Position already exists for the given portfolio and asset");
            } else {
                throw e;
            }
        }
        return PositionResponse.of(position);

    }
}
