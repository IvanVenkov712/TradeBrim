package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.domain.Position;
import ivan.tradebrim.portfolio.dto.CreatePositionRequest;
import ivan.tradebrim.portfolio.dto.PositionResponse;
import ivan.tradebrim.portfolio.exception.PortfolioNotFoundException;
import ivan.tradebrim.portfolio.exception.PositionAlreadyExistsException;
import ivan.tradebrim.portfolio.exception.PositionNotFoundException;
import ivan.tradebrim.portfolio.repository.PortfolioRepository;
import ivan.tradebrim.portfolio.repository.PositionRepository;
import ivan.tradebrim.portfolio.util.ConstraintValidationUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.util.List;
import java.util.UUID;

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
            positionRepository.saveAndFlush(position);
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

    @Transactional(readOnly = true)
    public List<PositionResponse> getByPortfolioId(UUID userId, UUID portfolioId) {
        if(!portfolioRepository.existsByIdAndUserId(portfolioId, userId)) {
            throw new PortfolioNotFoundException("Portfolio not found");
        }
        return positionRepository.findByPortfolioId(portfolioId)
            .stream()
            .map(PositionResponse::of)
            .toList();
    }

    @Transactional(readOnly = true)
    public PositionResponse getPositionByPortfolioAndAsset(
        UUID userId, UUID portfolioId, String asset
    ) {
        if(!portfolioRepository.existsByIdAndUserId(portfolioId, userId)) {
            throw new PortfolioNotFoundException("Portfolio not found");
        }
        return positionRepository.findByPortfolio_IdAndAsset(portfolioId, asset)
            .map(PositionResponse::of)
            .orElseThrow(() -> new PositionNotFoundException(
                "Position not found for the given portfolio and asset"
            ));
    }

    @Transactional(readOnly = true)
    public PositionResponse getPositionById(UUID positionId) {
        return positionRepository.findById(positionId)
            .map(PositionResponse::of)
            .orElseThrow(() -> new PositionNotFoundException(
                "Position not found for the given ID"
            ));
    }

    /**
     * Atomically reserves units from the difference between total and already reserved units.
     *
     * @param portfolioId the portfolio holding the position
     * @param asset the asset identifier
     * @param quantity the whole units to reserve
     * @return whether a position with sufficient available units was updated
     */
    @Transactional
    public boolean tryReserveQuantity(UUID portfolioId, String asset, BigInteger quantity) {
        int updatedRows = positionRepository.reserveQuantity(portfolioId, asset, quantity);
        return updatedRows > 0;
    }

    /**
     * Releases reserved units while preserving the total position quantity.
     *
     * @param portfolioId the portfolio holding the position
     * @param asset the asset identifier
     * @param quantity the recorded reservation to release
     * @return whether a position with sufficient reserved units was updated
     */
    @Transactional
    public boolean tryReleaseReservedQuantity(UUID portfolioId, String asset, BigInteger quantity) {
        int updatedRows = positionRepository.releaseReservedQuantity(portfolioId, asset, quantity);
        return updatedRows > 0;
    }

    /**
     * Adds units to a position or creates the position with that quantity.
     *
     * @param portfolioId the portfolio to update
     * @param asset the asset identifier
     * @param quantity the whole units to add
     * @throws PositionNotFoundException if the operation updates no rows
     */
    @Transactional
    public void addQuantity(UUID portfolioId, String asset, BigInteger quantity) {
        int updatedRows = positionRepository.addQuantity(portfolioId, asset, quantity);
        if (updatedRows == 0) {
            throw new PositionNotFoundException(
                "Position could not be created or updated for the given portfolio and asset"
            );
        }
    }

    @Transactional
    public boolean tryWithdrawQuantity(UUID portfolioId, String asset, BigInteger quantity) {
        int updatedRows = positionRepository.withdrawQuantity(portfolioId, asset, quantity);
        return updatedRows > 0;
    }
}
