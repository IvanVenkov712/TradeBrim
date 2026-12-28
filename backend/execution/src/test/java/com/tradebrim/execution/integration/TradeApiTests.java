package com.tradebrim.execution.integration;

import com.tradebrim.execution.support.PostgresTestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PostgresTestcontainersConfiguration.class)
class TradeApiTests {
    private static final OffsetDateTime TRADE_TIME = OffsetDateTime.parse("2026-01-02T10:00:00Z");
    private static final KeyPair SIGNING_KEY = newSigningKey();
    private static final JwtEncoder ENCODER = encoder(SIGNING_KEY);
    private static final JwtEncoder OTHER_ENCODER = encoder(newSigningKey());
    private final UUID trader = UUID.randomUUID();
    private final UUID otherTrader = UUID.randomUUID();
    private final UUID portfolio = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @Value("${app.jwt.issuer}")
    private String issuer;
    @Value("${app.jwt.audience}")
    private String audience;
    @TestBean(enforceOverride = true)
    private RSAPublicKey publicKey;

    static RSAPublicKey publicKey() {
        return (RSAPublicKey) SIGNING_KEY.getPublic();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/trades", "/api/trades/00000000-0000-0000-0000-000000000001"})
    void requiresAuthentication(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/trades", "/api/trades/00000000-0000-0000-0000-000000000001"})
    void rejectsUntrustedSignatureAndInvalidClaims(String path) throws Exception {
        Instant now = Instant.now();
        List<String> invalidTokens = List.of(
            bearer(OTHER_ENCODER, claims(trader.toString()).build()),
            bearer(ENCODER, claims(trader.toString()).issuer("wrong-issuer").build()),
            bearer(ENCODER, claims(trader.toString()).audience(List.of("wrong-audience")).build()),
            bearer(ENCODER, claims("not-a-uuid").build()),
            bearer(ENCODER, claims(trader.toString()).issuedAt(now.minusSeconds(600))
                .expiresAt(now.minusSeconds(300)).build())
        );
        for (String token : invalidTokens) {
            mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/trades", "/api/trades/00000000-0000-0000-0000-000000000001"})
    void requiresTraderRole(String path) throws Exception {
        String admin = bearer(ENCODER, claims(trader.toString()).claim("role", "ADMIN").build());

        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, admin))
            .andExpect(status().isForbidden());
    }

    @Test
    void returnsOwnTradeAndHidesForeignOrMissingTrades() throws Exception {
        StoredTrade own = insertTrade(trader, "ACME", "BUY", "12.50", TRADE_TIME);
        StoredTrade foreign = insertTrade(otherTrader, "ACME", "BUY", "12.50", TRADE_TIME);
        String authorization = traderBearer();

        mvc.perform(get("/api/trades/{tradeId}", own.id()).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tradeId").value(own.id().toString()))
            .andExpect(jsonPath("$.orderId").value(own.orderId().toString()))
            .andExpect(jsonPath("$.userId").value(trader.toString()))
            .andExpect(jsonPath("$.portfolioId").value(portfolio.toString()))
            .andExpect(jsonPath("$.asset").value("ACME"))
            .andExpect(jsonPath("$.side").value("BUY"))
            .andExpect(jsonPath("$.orderQuantity").value(7))
            .andExpect(jsonPath("$.executionQuantity").value(7))
            .andExpect(jsonPath("$.executionPrice").value(12.5));

        mvc.perform(get("/api/trades/{tradeId}", foreign.id()).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/trades/{tradeId}", UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/trades/{tradeId}", "invalid").header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isBadRequest());
    }

    @Test
    void combinesFiltersWithinTradersOwnTrades() throws Exception {
        StoredTrade low = insertTrade(trader, "ACME-A", "BUY", "10.00", TRADE_TIME);
        StoredTrade high = insertTrade(trader, "ACME-B", "BUY", "20.00", TRADE_TIME.minusHours(1));
        insertTrade(trader, "ACME-C", "BUY", "9.99", TRADE_TIME);
        insertTrade(trader, "ACME-D", "BUY", "20.01", TRADE_TIME);
        insertTrade(trader, "ACME-E", "SELL", "15.00", TRADE_TIME);
        insertTrade(trader, "OTHER", "BUY", "15.00", TRADE_TIME);
        insertTrade(otherTrader, "ACME-F", "BUY", "15.00", TRADE_TIME);

        mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, traderBearer())
                .param("asset", "acme").param("side", "BUY")
                .param("minPrice", "10").param("maxPrice", "20")
                .param("sort", "executionPrice,desc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[*].tradeId", contains(high.id().toString(), low.id().toString())))
            .andExpect(jsonPath("$.content[*].userId", contains(trader.toString(), trader.toString())))
            .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void supportsIdentifierAndTimeFiltersWithoutExposingForeignTrades() throws Exception {
        StoredTrade own = insertTrade(trader, "ACME", "BUY", "15.00", TRADE_TIME);
        StoredTrade foreign = insertTrade(otherTrader, "ACME", "BUY", "15.00", TRADE_TIME);
        StoredTrade otherPortfolio = insertTrade(trader, "ACME", "BUY", "15.00", TRADE_TIME);
        jdbc.sql("update approved_orders set portfolio_id = :portfolio where id = :id")
            .param("portfolio", UUID.randomUUID()).param("id", otherPortfolio.orderId()).update();
        insertTrade(trader, "ACME", "BUY", "15.00", TRADE_TIME.minusHours(1));
        insertTrade(trader, "ACME", "BUY", "15.00", TRADE_TIME.plusHours(1));
        String authorization = traderBearer();

        mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization)
                .param("portfolioId", portfolio.toString())
                .param("createdAfter", TRADE_TIME.toInstant().toString())
                .param("createdBefore", TRADE_TIME.toInstant().toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[*].tradeId", contains(own.id().toString())))
            .andExpect(jsonPath("$.totalElements").value(1));

        mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization)
                .param("orderId", own.orderId().toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[*].tradeId", contains(own.id().toString())));

        mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization)
                .param("tradeId", own.id().toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[*].tradeId", contains(own.id().toString())));

        mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization)
                .param("tradeId", foreign.id().toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content", hasSize(0)))
            .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void filtersByQuantityTypeStateAndUpdateTime() throws Exception {
        StoredTrade own = insertTrade(trader, "ACME", "BUY", "15.00", TRADE_TIME);
        String authorization = traderBearer();
        String timestamp = TRADE_TIME.toInstant().toString();

        mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization)
                .param("minQuantity", "7").param("maxQuantity", "7")
                .param("type", "MARKET").param("state", "EXECUTED")
                .param("updatedAfter", timestamp).param("updatedBefore", timestamp))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[*].tradeId", contains(own.id().toString())));

        var excludingFilters = Map.of(
            "minQuantity", "8",
            "maxQuantity", "6",
            "type", "LIMIT",
            "state", "PENDING_EXECUTION",
            "updatedAfter", TRADE_TIME.plusSeconds(1).toInstant().toString(),
            "updatedBefore", TRADE_TIME.minusSeconds(1).toInstant().toString()
        );
        for (var filter : excludingFilters.entrySet()) {
            mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization)
                    .param(filter.getKey(), filter.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
        }
    }

    @Test
    void paginatesOnlyOwnTradesUsingStableDefaultSort() throws Exception {
        long idPrefix = UUID.randomUUID().getMostSignificantBits();
        StoredTrade higherId = insertTrade(new UUID(idPrefix, 2), trader, "ACME", "BUY", "15.00", TRADE_TIME);
        StoredTrade newest = insertTrade(trader, "ACME", "BUY", "12.00", TRADE_TIME.plusHours(1));
        StoredTrade lowerId = insertTrade(new UUID(idPrefix, 1), trader, "ACME", "SELL", "10.00", TRADE_TIME);
        insertTrade(otherTrader, "ACME", "SELL", "30.00", TRADE_TIME.plusHours(2));
        var expectedIds = List.of(newest.id().toString(), lowerId.id().toString(), higherId.id().toString());
        String authorization = traderBearer();

        mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[*].tradeId", contains(expectedIds.toArray(String[]::new))))
            .andExpect(jsonPath("$.size").value(20));

        for (int page = 0; page < expectedIds.size(); page++) {
            mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization)
                    .param("page", Integer.toString(page)).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].tradeId", contains(expectedIds.get(page))))
                .andExpect(jsonPath("$.number").value(page))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3));
        }

        mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization)
                .param("page", "3").param("size", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content", hasSize(0)))
            .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void rejectsInvalidListParameters() throws Exception {
        String authorization = traderBearer();

        mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization)
                .param("minPrice", "invalid"))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization)
                .param("sort", "unknownField,asc"))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/trades").header(HttpHeaders.AUTHORIZATION, authorization)
                .param("page", Integer.toString(Integer.MAX_VALUE)).param("size", "2"))
            .andExpect(status().isBadRequest());
    }

    private StoredTrade insertTrade(UUID owner, String asset, String side, String price, OffsetDateTime createdAt) {
        return insertTrade(UUID.randomUUID(), owner, asset, side, price, createdAt);
    }

    private StoredTrade insertTrade(
        UUID tradeId, UUID owner, String asset, String side, String price, OffsetDateTime createdAt
    ) {
        UUID orderId = UUID.randomUUID();
        jdbc.sql("""
            insert into approved_orders (id, user_id, portfolio_id, quantity, asset, side, type, state)
            values (:id, :owner, :portfolio, 7, :asset, :side, 'MARKET', 'EXECUTED')
            """).param("id", orderId).param("owner", owner).param("portfolio", portfolio)
            .param("asset", asset).param("side", side).update();
        jdbc.sql("""
            insert into trades (id, order_id, execution_quantity, execution_price, created_at, updated_at)
            values (:id, :order, 7, :price, :createdAt, :createdAt)
            """).param("id", tradeId).param("order", orderId).param("price", new BigDecimal(price))
            .param("createdAt", createdAt).update();
        return new StoredTrade(tradeId, orderId);
    }

    private String traderBearer() {
        return bearer(ENCODER, claims(trader.toString()).build());
    }

    private JwtClaimsSet.Builder claims(String subject) {
        Instant now = Instant.now();
        return JwtClaimsSet.builder().issuer(issuer).audience(List.of(audience)).subject(subject)
            .issuedAt(now).expiresAt(now.plusSeconds(300)).claim("role", "TRADER");
    }

    private static String bearer(JwtEncoder encoder, JwtClaimsSet claims) {
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    private static JwtEncoder encoder(KeyPair key) {
        return NimbusJwtEncoder.withKeyPair((RSAPublicKey) key.getPublic(), (RSAPrivateKey) key.getPrivate())
            .algorithm(SignatureAlgorithm.RS256).build();
    }

    private static KeyPair newSigningKey() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("RSA key generation is unavailable", ex);
        }
    }

    private record StoredTrade(UUID id, UUID orderId) {
    }
}
