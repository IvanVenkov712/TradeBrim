package com.tradebrim.order.controller;

import com.tradebrim.order.config.SecurityConfig;
import com.tradebrim.order.dto.CreateOrderRequest;
import com.tradebrim.order.dto.OrderFilter;
import com.tradebrim.order.dto.OrderResponse;
import com.tradebrim.order.enums.OrderSide;
import com.tradebrim.order.enums.OrderState;
import com.tradebrim.order.enums.OrderType;
import com.tradebrim.order.exception.IdempotencyConflictException;
import com.tradebrim.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigInteger;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import(SecurityConfig.class)
class OrderHttpTest {
    private static final String CREATE_BODY = """
        {"portfolioId":"%s","quantity":%s,"asset":"AAPL","side":"BUY","type":"MARKET"}
        """;
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");
    private static final PageRequest DEFAULT_PAGE = PageRequest.of(0, 20,
        Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")));

    private final UUID traderId = UUID.randomUUID();
    private final UUID portfolioId = UUID.randomUUID();
    private final UUID idempotencyKey = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private JwtDecoder jwtDecoder;
    @MockitoBean
    private OrderService orders;

    @Test
    void requiresAuthenticationForOrderEndpoints() throws Exception {
        mvc.perform(validCreate()).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders/{orderId}", orderId)).andExpect(status().isUnauthorized());

        verifyNoInteractions(orders);
    }

    @Test
    void rejectsTokenWhenDecoderRejectsIt() throws Exception {
        var token = "rejected-token";
        when(jwtDecoder.decode(token)).thenThrow(new BadJwtException("Invalid JWT"));

        mvc.perform(validCreate().header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders/{orderId}", orderId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(orders);
    }

    @ParameterizedTest
    @ValueSource(strings = {"VIEWER", "ADMIN"})
    void requiresTraderRoleForOrderEndpoints(String role) throws Exception {
        var authorization = bearerFor(role);

        mvc.perform(validCreate().header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/orders").header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/orders/{orderId}", orderId).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isForbidden());

        verifyNoInteractions(orders);
    }

    @Test
    void createsOrderForJwtSubject() throws Exception {
        var authorization = bearerFor("TRADER");
        var request = new CreateOrderRequest(portfolioId, BigInteger.TWO, "AAPL", OrderSide.BUY, OrderType.MARKET);
        when(orders.createOrder(traderId, idempotencyKey, request)).thenReturn(orderResponse());

        mvc.perform(validCreate().header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(orderId.toString()))
            .andExpect(jsonPath("$.userId").value(traderId.toString()))
            .andExpect(jsonPath("$.portfolioId").value(portfolioId.toString()))
            .andExpect(jsonPath("$.quantity").value(2))
            .andExpect(jsonPath("$.state").value("PENDING_APPROVAL"));
    }

    @Test
    void rejectsMissingIdempotencyKey() throws Exception {
        mvc.perform(post("/api/orders/create")
                .header(HttpHeaders.AUTHORIZATION, bearerFor("TRADER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(CREATE_BODY.formatted(portfolioId, 2)))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(orders);
    }

    @Test
    void rejectsMalformedIdempotencyKey() throws Exception {
        mvc.perform(post("/api/orders/create")
                .header(HttpHeaders.AUTHORIZATION, bearerFor("TRADER"))
                .header("Idempotency-Key", "not-a-uuid")
                .contentType(MediaType.APPLICATION_JSON)
                .content(CREATE_BODY.formatted(portfolioId, 2)))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(orders);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "null", "1.5"})
    void rejectsInvalidOrderQuantity(String quantity) throws Exception {
        mvc.perform(validCreate()
                .header(HttpHeaders.AUTHORIZATION, bearerFor("TRADER"))
                .content(CREATE_BODY.formatted(portfolioId, quantity)))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(orders);
    }

    @ParameterizedTest
    @CsvSource({"false,AAPL,BUY,MARKET", "true,'',BUY,MARKET", "true,AAPL,INVALID,MARKET", "true,AAPL,BUY,INVALID"})
    void rejectsInvalidOrderFields(boolean hasPortfolio, String asset, String side, String type) throws Exception {
        String portfolio = hasPortfolio ? "\"" + portfolioId + "\"" : "null";
        String invalidBody = """
            {"portfolioId":%s,"quantity":2,"asset":"%s","side":"%s","type":"%s"}
            """.formatted(portfolio, asset, side, type);

        mvc.perform(validCreate().header(HttpHeaders.AUTHORIZATION, bearerFor("TRADER")).content(invalidBody))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(orders);
    }

    @Test
    void mapsIdempotencyConflictToHttp409() throws Exception {
        var authorization = bearerFor("TRADER");
        var request = new CreateOrderRequest(portfolioId, BigInteger.TWO, "AAPL", OrderSide.BUY, OrderType.MARKET);
        var message = "Conflicting orders for the same operation";
        when(orders.createOrder(traderId, idempotencyKey, request))
            .thenThrow(new IdempotencyConflictException(message));

        mvc.perform(validCreate().header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isConflict())
            .andExpect(content().string(message));
    }

    @Test
    void searchesWithinJwtSubjectScopeAndBindsFiltersAndPagination() throws Exception {
        var authorization = bearerFor("TRADER");
        var filter = new OrderFilter(null, BigInteger.ONE, null, "AAPL", null, null,
            OrderState.PENDING_APPROVAL, null, null, null, null);
        var page = PageRequest.of(1, 2, Sort.by(Sort.Order.asc("quantity"), Sort.Order.asc("id")));
        when(orders.search(traderId, filter, page))
            .thenReturn(new PageImpl<>(List.of(orderResponse()), page, 3));

        mvc.perform(get("/api/orders").header(HttpHeaders.AUTHORIZATION, authorization)
                .param("userId", UUID.randomUUID().toString())
                .param("asset", "AAPL")
                .param("state", "PENDING_APPROVAL")
                .param("minQuantity", "1")
                .param("page", "1")
                .param("size", "2")
                .param("sort", "quantity,asc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content.length()").value(1))
            .andExpect(jsonPath("$.content[0].id").value(orderId.toString()))
            .andExpect(jsonPath("$.content[0].userId").value(traderId.toString()));
    }

    @Test
    void searchesRequestedOrderIdWithinJwtSubjectScope() throws Exception {
        var authorization = bearerFor("TRADER");
        var foreignOrderId = UUID.randomUUID();
        var filter = new OrderFilter(foreignOrderId, null, null, null, null, null,
            null, null, null, null, null);
        when(orders.search(traderId, filter, DEFAULT_PAGE)).thenReturn(Page.empty(DEFAULT_PAGE));

        mvc.perform(get("/api/orders").header(HttpHeaders.AUTHORIZATION, authorization)
                .param("orderId", foreignOrderId.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"orderId,not-a-uuid", "minQuantity,not-a-number", "state,UNKNOWN", "createdAfter,not-a-date"})
    void rejectsInvalidSearchFilter(String parameter, String value) throws Exception {
        mvc.perform(get("/api/orders").header(HttpHeaders.AUTHORIZATION, bearerFor("TRADER"))
                .param(parameter, value))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(orders);
    }

    @Test
    void getsOrderByPathIdForJwtSubject() throws Exception {
        var authorization = bearerFor("TRADER");
        when(orders.getById(traderId, orderId)).thenReturn(orderResponse());

        mvc.perform(get("/api/orders/{orderId}", orderId).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(orderId.toString()))
            .andExpect(jsonPath("$.userId").value(traderId.toString()))
            .andExpect(jsonPath("$.state").value("PENDING_APPROVAL"));
    }

    @Test
    void rejectsMalformedOrderPathId() throws Exception {
        mvc.perform(get("/api/orders/{orderId}", "not-a-uuid")
                .header(HttpHeaders.AUTHORIZATION, bearerFor("TRADER")))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(orders);
    }

    private MockHttpServletRequestBuilder validCreate() {
        return post("/api/orders/create")
            .header("Idempotency-Key", idempotencyKey.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(CREATE_BODY.formatted(portfolioId, 2));
    }

    private String bearerFor(String role) {
        var token = "test-token";
        var jwt = Jwt.withTokenValue(token).header("alg", "RS256")
            .subject(traderId.toString()).claim("role", role).build();
        when(jwtDecoder.decode(token)).thenReturn(jwt);
        return "Bearer " + token;
    }

    private OrderResponse orderResponse() {
        return new OrderResponse(orderId, traderId, portfolioId, BigInteger.TWO, "AAPL", OrderSide.BUY,
            OrderType.MARKET, OrderState.PENDING_APPROVAL, null, CREATED_AT, CREATED_AT);
    }
}
