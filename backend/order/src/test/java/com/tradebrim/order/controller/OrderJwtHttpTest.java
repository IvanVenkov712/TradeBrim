package com.tradebrim.order.controller;

import com.tradebrim.order.config.JwtConfig;
import com.tradebrim.order.config.SecurityConfig;
import com.tradebrim.order.dto.OrderFilter;
import com.tradebrim.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import({SecurityConfig.class, JwtConfig.class})
class OrderJwtHttpTest {
    private static final String ISSUER = "tradebrim-auth-service";
    private static final String AUDIENCE = "tradebrim-api";
    private static final UUID TRADER_ID = UUID.randomUUID();
    private static final KeyPair SIGNING_KEY = newKeyPair();
    private static final KeyPair UNTRUSTED_KEY = newKeyPair();

    @Autowired
    private MockMvc mvc;
    @TestBean
    private RSAPublicKey publicKey;
    @MockitoBean
    private OrderService orders;

    @Test
    void acceptsValidSignedTokenAndUsesItsSubject() throws Exception {
        when(orders.search(eq(TRADER_ID), any(OrderFilter.class), any(Pageable.class)))
            .thenReturn(Page.empty());

        mvc.perform(get("/api/orders").header(HttpHeaders.AUTHORIZATION,
                bearer(SIGNING_KEY, ISSUER, AUDIENCE, Instant.now().plusSeconds(300), TRADER_ID.toString())))
            .andExpect(status().isOk());

        verify(orders).search(eq(TRADER_ID), any(OrderFilter.class), any(Pageable.class));
    }

    @ParameterizedTest
    @EnumSource(InvalidToken.class)
    void rejectsInvalidToken(InvalidToken invalid) throws Exception {
        var key = invalid == InvalidToken.SIGNATURE ? UNTRUSTED_KEY : SIGNING_KEY;
        var issuer = invalid == InvalidToken.ISSUER ? "untrusted-issuer" : ISSUER;
        var audience = invalid == InvalidToken.AUDIENCE ? "other-api" : AUDIENCE;
        var expiry = Instant.now().plusSeconds(invalid == InvalidToken.EXPIRED ? -300 : 300);

        mvc.perform(get("/api/orders").header(HttpHeaders.AUTHORIZATION,
                bearer(key, issuer, audience, expiry, TRADER_ID.toString())))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(orders);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"not-a-uuid", "1-1-1-1-1"})
    void rejectsMissingOrInvalidSubjectOnEveryOrderEndpoint(String subject) throws Exception {
        var authorization = bearer(SIGNING_KEY, ISSUER, AUDIENCE, Instant.now().plusSeconds(300), subject);

        mvc.perform(post("/api/orders/create")
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"portfolioId":"%s","quantity":2,"asset":"AAPL","side":"BUY","type":"MARKET"}
                    """.formatted(UUID.randomUUID())))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders").header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders/{orderId}", UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(orders);
    }

    private static RSAPublicKey publicKey() {
        return (RSAPublicKey) SIGNING_KEY.getPublic();
    }

    private static KeyPair newKeyPair() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA key generation is unavailable", e);
        }
    }

    private String bearer(KeyPair key, String issuer, String audience, Instant expiresAt, String subject) {
        var encoder = NimbusJwtEncoder.withKeyPair((RSAPublicKey) key.getPublic(), (RSAPrivateKey) key.getPrivate())
            .build();
        var claims = JwtClaimsSet.builder()
            .issuer(issuer)
            .audience(List.of(audience))
            .issuedAt(Instant.now().minusSeconds(600))
            .expiresAt(expiresAt)
            .claim("role", "TRADER");
        if (subject != null) {
            claims.subject(subject);
        }
        var header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    private enum InvalidToken {
        SIGNATURE, ISSUER, AUDIENCE, EXPIRED
    }
}
