package com.tradebrim.portfolio.controller;

import com.tradebrim.portfolio.config.SecurityConfig;
import com.tradebrim.portfolio.domain.Portfolio;
import com.tradebrim.portfolio.domain.Position;
import com.tradebrim.portfolio.repository.PortfolioRepository;
import com.tradebrim.portfolio.repository.PositionRepository;
import com.tradebrim.portfolio.service.PortfolioService;
import com.tradebrim.portfolio.service.PositionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PortfolioController.class)
@Import({SecurityConfig.class, PortfolioService.class, PositionService.class})
class PortfolioHttpTest {
    private static final String VALID_CREATE = """
        {"name":"Trading","initialCash":100.00}
        """;

    private final UUID userId = UUID.randomUUID();
    private final UUID portfolioId = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private PortfolioRepository portfolios;
    @MockitoBean
    private PositionRepository positions;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void deniesUnauthenticatedReadsAndCreates() throws Exception {
        mvc.perform(get("/api/portfolios/all")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/portfolios/{id}", portfolioId)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/portfolios/{id}/positions", portfolioId)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/portfolios/{id}/positions/AAPL", portfolioId)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/portfolios/create").contentType(MediaType.APPLICATION_JSON).content(VALID_CREATE))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(portfolios, positions);
    }

    @Test
    void rejectsAuthenticatedUserWithoutTraderRole() throws Exception {
        var authorization = bearerFor(userId, "VIEWER");

        mvc.perform(get("/api/portfolios/all").header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isForbidden());

        verifyNoInteractions(portfolios, positions);
    }

    @Test
    void traderCanListAndReadOwnPortfolio() throws Exception {
        var authorization = bearerFor(userId, "TRADER");
        var portfolio = portfolioOwnedBy(userId);
        when(portfolios.findByUserId(userId)).thenReturn(List.of(portfolio));
        when(portfolios.findById(portfolioId)).thenReturn(Optional.of(portfolio));

        mvc.perform(get("/api/portfolios/all").header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value(portfolioId.toString()))
            .andExpect(jsonPath("$[0].userId").value(userId.toString()));
        mvc.perform(get("/api/portfolios/{id}", portfolioId).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(portfolioId.toString()))
            .andExpect(jsonPath("$.userId").value(userId.toString()));
    }

    @Test
    void traderCanListAndReadOwnPositions() throws Exception {
        var authorization = bearerFor(userId, "TRADER");
        var position = new Position(portfolioOwnedBy(userId), "AAPL", BigInteger.TWO);
        when(portfolios.existsByIdAndUserId(portfolioId, userId)).thenReturn(true);
        when(positions.findByPortfolioId(portfolioId)).thenReturn(List.of(position));
        when(positions.findByPortfolio_IdAndAsset(portfolioId, "AAPL")).thenReturn(Optional.of(position));

        mvc.perform(get("/api/portfolios/{id}/positions", portfolioId).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].portfolioId").value(portfolioId.toString()))
            .andExpect(jsonPath("$[0].asset").value("AAPL"));
        mvc.perform(get("/api/portfolios/{id}/positions/AAPL", portfolioId).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.portfolioId").value(portfolioId.toString()))
            .andExpect(jsonPath("$.asset").value("AAPL"))
            .andExpect(jsonPath("$.quantity").value(2));
    }

    @Test
    void returnsNotFoundForForeignPortfolioAndItsPositions() throws Exception {
        var authorization = bearerFor(userId, "TRADER");
        var otherOwner = UUID.randomUUID();
        when(portfolios.findById(portfolioId)).thenReturn(Optional.of(portfolioOwnedBy(otherOwner)));
        when(portfolios.existsByIdAndUserId(portfolioId, userId)).thenReturn(false);

        mvc.perform(get("/api/portfolios/{id}", portfolioId).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/portfolios/{id}/positions", portfolioId).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/portfolios/{id}/positions/AAPL", portfolioId).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isNotFound());

        verifyNoInteractions(positions);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"name\":\"A!\",\"initialCash\":100.00}",
        "{\"name\":\"Trading\",\"initialCash\":0}",
        "{\"name\":\"Trading\"}",
        "{\"initialCash\":100.00}"
    })
    void rejectsInvalidCreateRequest(String body) throws Exception {
        var authorization = bearerFor(userId, "TRADER");

        mvc.perform(post("/api/portfolios/create").header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(portfolios, positions);
    }

    private String bearerFor(UUID subject, String role) {
        var token = subject.toString();
        var jwt = Jwt.withTokenValue(token).header("alg", "RS256").subject(token).claim("role", role).build();
        when(jwtDecoder.decode(token)).thenReturn(jwt);
        return "Bearer " + token;
    }

    private Portfolio portfolioOwnedBy(UUID owner) {
        var portfolio = new Portfolio(owner, "Trading", new BigDecimal("100.00"));
        ReflectionTestUtils.setField(portfolio, "id", portfolioId);
        return portfolio;
    }
}
