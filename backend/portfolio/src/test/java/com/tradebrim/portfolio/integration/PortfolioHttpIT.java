package com.tradebrim.portfolio.integration;

import com.tradebrim.portfolio.repository.PortfolioRepository;
import com.tradebrim.portfolio.support.PostgresTestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.security.interfaces.RSAPublicKey;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@AutoConfigureMockMvc
@Import(PostgresTestcontainersConfiguration.class)
@MockitoBean(types = {RSAPublicKey.class, JwtDecoder.class})
class PortfolioHttpIT {
    private static final String PORTFOLIO_NAME = "Practice Portfolio";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private PortfolioRepository portfolios;

    @Test
    void enforcesPortfolioNameUniquenessPerUser() throws Exception {
        var firstUser = UUID.randomUUID();
        var secondUser = UUID.randomUUID();

        createPortfolio(firstUser, 100)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(firstUser.toString()))
            .andExpect(jsonPath("$.name").value(PORTFOLIO_NAME));
        createPortfolio(firstUser, 200).andExpect(status().isConflict());
        createPortfolio(secondUser, 200)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.userId").value(secondUser.toString()))
            .andExpect(jsonPath("$.name").value(PORTFOLIO_NAME));

        assertThat(portfolios.findByUserId(firstUser)).singleElement().satisfies(portfolio -> {
            assertThat(portfolio.getName()).isEqualTo(PORTFOLIO_NAME);
            assertThat(portfolio.getCash()).isEqualByComparingTo("100");
        });
        assertThat(portfolios.findByUserId(secondUser)).singleElement().satisfies(portfolio -> {
            assertThat(portfolio.getName()).isEqualTo(PORTFOLIO_NAME);
            assertThat(portfolio.getCash()).isEqualByComparingTo("200");
        });
    }

    private ResultActions createPortfolio(UUID userId, int initialCash) throws Exception {
        return mvc.perform(post("/api/portfolios/create")
            .with(jwt().jwt(token -> token.subject(userId.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_TRADER")))
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"name":"%s","initialCash":%d}
                """.formatted(PORTFOLIO_NAME, initialCash)));
    }
}
