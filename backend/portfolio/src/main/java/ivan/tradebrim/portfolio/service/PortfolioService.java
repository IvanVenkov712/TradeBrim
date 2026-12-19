package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.domain.Portfolio;
import ivan.tradebrim.portfolio.dto.PortfolioCreateRequest;
import ivan.tradebrim.portfolio.dto.PortfolioResponse;
import ivan.tradebrim.portfolio.exception.PortfolioAlreadyExistsException;
import ivan.tradebrim.portfolio.exception.PortfolioNotFoundException;
import ivan.tradebrim.portfolio.repository.PortfolioRepository;
import ivan.tradebrim.portfolio.repository.PositionRepository;
import ivan.tradebrim.portfolio.util.ConstraintValidationUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PortfolioService {
    private final PortfolioRepository portfolioRepository;

    @Transactional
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

    @Transactional(readOnly = true)
    public List<PortfolioResponse> getPortfoliosForUser(UUID userId) {
        // POTENTIAL ISSUE: N + 1 query problem when fetching portfolios and their positions.
        // Consider using a fetch join or batch fetching to optimize performance.
        List<Portfolio> portfolios = portfolioRepository.findByUserId(userId);
        return portfolios.stream()
            .map(PortfolioResponse::of)
            .toList();
    }

    @Transactional(readOnly = true)
    public PortfolioResponse getPortfolio(UUID portfolioId) {
        Portfolio portfolio = portfolioRepository.findById(portfolioId)
            .orElseThrow(() -> new IllegalArgumentException("Portfolio not found"));
        return PortfolioResponse.of(portfolio);
    }

    @Transactional
    public void deletePortfolio(UUID portfolioId) {
        portfolioRepository.deleteById(portfolioId);
    }

    @Transactional
    public boolean reserveCash(UUID portfolioId, BigDecimal amount) {
        int updatedRows = portfolioRepository.reserveCash(portfolioId, amount);
        return updatedRows > 0;
    }

    @Transactional
    public void releaseCash(UUID portfolioId, BigDecimal amount) {
        Portfolio portfolio = portfolioRepository.findById(portfolioId)
            .orElseThrow(() -> new PortfolioNotFoundException("Portfolio not found"));
        if (portfolio.getReservedCash().compareTo(amount) < 0) {
            throw new IllegalArgumentException("Cannot release more cash than reserved");
        }
        portfolio.setReservedCash(portfolio.getReservedCash().subtract(amount));
        portfolioRepository.save(portfolio);
    }
}
