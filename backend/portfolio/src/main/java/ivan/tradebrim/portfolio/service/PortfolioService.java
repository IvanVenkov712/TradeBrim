package ivan.tradebrim.portfolio.service;

import ivan.tradebrim.portfolio.domain.Portfolio;
import ivan.tradebrim.portfolio.dto.PortfolioCreateRequest;
import ivan.tradebrim.portfolio.dto.PortfolioResponse;
import ivan.tradebrim.portfolio.exception.PortfolioAlreadyExistsException;
import ivan.tradebrim.portfolio.exception.PortfolioNotFoundException;
import ivan.tradebrim.portfolio.repository.PortfolioRepository;
import ivan.tradebrim.portfolio.util.ConstraintValidationUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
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
            portfolioRepository.saveAndFlush(portfolio);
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
        List<Portfolio> portfolios = portfolioRepository.findByUserId(userId);
        return portfolios.stream()
            .map(PortfolioResponse::of)
            .toList();
    }

    @Transactional(readOnly = true)
    public PortfolioResponse getPortfolio(UUID userId, UUID portfolioId) {
        Portfolio portfolio = portfolioRepository.findById(portfolioId)
            .orElseThrow(() -> new PortfolioNotFoundException("Portfolio not found"));
        if (!portfolio.getUserId().equals(userId)) {
            throw new PortfolioNotFoundException("Portfolio not found");
        }
        return PortfolioResponse.of(portfolio);
    }

    @Transactional(readOnly = true)
    public PortfolioResponse getPortfolioByName(UUID userId, String portfolioName) {
        Portfolio portfolio = portfolioRepository.findByUserIdAndName(userId, portfolioName)
            .orElseThrow(() -> new PortfolioNotFoundException("Portfolio not found"));
        return PortfolioResponse.of(portfolio);
    }

    @Transactional(readOnly = true)
    public boolean existsByIdAndUserId(UUID portfolioId, UUID userId) {
        return portfolioRepository.existsByIdAndUserId(portfolioId, userId);
    }

    /**
     * Atomically reserves cash from the difference between total and already reserved cash.
     *
     * @param portfolioId the portfolio to reserve cash in
     * @param amount the amount to reserve
     * @return whether a portfolio with sufficient available cash was updated
     */
    @Transactional
    public boolean tryReserveCash(UUID portfolioId, BigDecimal amount) {
        int updatedRows = portfolioRepository.reserveCash(portfolioId, amount);
        return updatedRows > 0;
    }

    /**
     * Releases part of the aggregate cash reservation while preserving total cash.
     *
     * @param portfolioId the portfolio holding the reservation
     * @param amount the recorded cash reservation to release
     * @return whether a portfolio with sufficient reserved cash was updated
     */
    @Transactional
    public boolean tryReleaseCash(UUID portfolioId, BigDecimal amount) {
        int updatedRows = portfolioRepository.releaseCash(portfolioId, amount);
        return updatedRows > 0;
    }

    @Transactional
    public boolean tryApplyCashChange(UUID portfolioId, BigDecimal amount) {
        int updatedRows = portfolioRepository.applyCashChange(portfolioId, amount);
        return updatedRows > 0;
    }

    @Transactional
    public boolean tryAddCash(UUID portfolioId, BigDecimal amount) {
        return portfolioRepository.addCash(portfolioId, amount) > 0;
    }

    /**
     * Debits the actual cost of a settled BUY. The resulting total cash may be negative.
     *
     * @param portfolioId the portfolio to debit
     * @param amount the execution cost
     * @return the resulting cash balance, or an empty result if the portfolio is missing
     */
    @Transactional
    public Optional<BigDecimal> withdrawCash(UUID portfolioId, BigDecimal amount) {
        return portfolioRepository.withdrawCash(portfolioId, amount);
    }
}
