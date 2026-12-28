package com.tradebrim.auth;

import com.tradebrim.auth.config.JwtConfig;
import com.tradebrim.auth.dto.LoginRequest;
import com.tradebrim.auth.dto.RegisterRequest;
import com.tradebrim.auth.dto.TokenResponse;
import com.tradebrim.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AuthApplicationTests {

    private static final String EXPECTED_ISSUER = "test-auth-service";
    private static final List<String> EXPECTED_AUDIENCE = List.of("test-api");
    private static final RegisterRequest ACCOUNT = new RegisterRequest(
        "trader_one", "Example Trader", "trader@example.test", "valid-password"
    );
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Value("${app.jwt.expiration-seconds}")
    private long expirationSeconds;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private UserRepository users;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwords;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void clearUsers() {
        users.deleteAllInBatch();
    }

    @Test
    void registersLogsInAndReturnsPublicProfile() throws Exception {
        assertThat(post("/api/auth/register", ACCOUNT).statusCode()).isEqualTo(201);
        var stored = users.findByUsername(ACCOUNT.username()).orElseThrow();
        assertThat(stored.getPasswordHash()).isNotEqualTo(ACCOUNT.password());
        assertThat(passwords.matches(ACCOUNT.password(), stored.getPasswordHash())).isTrue();

        TokenResponse token = loginSuccessfully(ACCOUNT);
        assertThat(token.tokenType()).isEqualTo("Bearer");
        assertThat(token.expiresIn()).isEqualTo(expirationSeconds);

        var claims = jwtDecoder.decode(token.accessToken());
        assertThat(claims.getClaimAsString("iss")).isEqualTo(EXPECTED_ISSUER);
        assertThat(claims.getAudience()).isEqualTo(EXPECTED_AUDIENCE);
        assertThat(claims.getSubject()).isEqualTo(stored.getId().toString());
        assertThat(claims.getClaimAsString("role")).isEqualTo(stored.getRole().name());

        var profile = profile(token.accessToken());
        assertThat(profile.statusCode()).isEqualTo(200);
        var expected = Map.of(
            "username", ACCOUNT.username(),
            "email", ACCOUNT.email(),
            "fullName", ACCOUNT.fullName()
        );
        assertThat(json.readTree(profile.body())).isEqualTo(json.valueToTree(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {"username", "email"})
    void rejectsDuplicateRegistration(String field) throws Exception {
        assertThat(post("/api/auth/register", ACCOUNT).statusCode()).isEqualTo(201);
        var original = users.findByUsername(ACCOUNT.username()).orElseThrow();

        assertThat(post("/api/auth/register", duplicateAccount(field)).statusCode()).isEqualTo(409);

        assertThat(users.findAll()).singleElement().satisfies(stored -> {
            assertThat(stored.getId()).isEqualTo(original.getId());
            assertThat(stored.getUsername()).isEqualTo(ACCOUNT.username());
            assertThat(stored.getEmail()).isEqualTo(ACCOUNT.email());
            assertThat(stored.getFullName()).isEqualTo(ACCOUNT.fullName());
            assertThat(stored.getPasswordHash()).isEqualTo(original.getPasswordHash());
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidRegistrations")
    void rejectsInvalidRegistration(String description, String field, String value) throws Exception {
        var request = new HashMap<>(Map.of(
            "username", ACCOUNT.username(),
            "email", ACCOUNT.email(),
            "fullName", ACCOUNT.fullName(),
            "password", ACCOUNT.password()
        ));
        if (value == null) {
            request.remove(field);
        } else {
            request.put(field, value);
        }

        var response = post("/api/auth/register", request);
        assertThat(users.count()).isZero();
        assertThat(response.statusCode()).isEqualTo(400);
    }

    private static Stream<Arguments> invalidRegistrations() {
        return Stream.of(
            arguments("missing username", "username", null),
            arguments("blank username", "username", " "),
            arguments("missing full name", "fullName", null),
            arguments("blank full name", "fullName", " "),
            arguments("missing email", "email", null),
            arguments("blank email", "email", " "),
            arguments("missing password", "password", null),
            arguments("blank password", "password", " "),
            arguments("malformed email", "email", "invalid-email"),
            arguments("username contains a hyphen", "username", "trader-one"),
            arguments("username starts with a digit", "username", "1trader"),
            arguments("username has 2 characters", "username", "ab"),
            arguments("username has 31 characters", "username", "a".repeat(31)),
            arguments("full name has 2 characters", "fullName", "ab"),
            arguments("full name has 65 characters", "fullName", "a".repeat(65)),
            arguments("password has 11 characters", "password", "a".repeat(11)),
            arguments("password has 73 ASCII bytes", "password", "a".repeat(73)),
            arguments("password exceeds 72 UTF-8 bytes", "password", "\u00e9".repeat(37)),
            arguments("password has 128 characters", "password", "a".repeat(128)),
            arguments("password has 129 characters", "password", "a".repeat(129))
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {3, 30})
    void acceptsUsernameLengthBoundaries(int length) throws Exception {
        var request = new RegisterRequest(
            "a".repeat(length), ACCOUNT.fullName(), ACCOUNT.email(), ACCOUNT.password()
        );
        assertThat(post("/api/auth/register", request).statusCode()).isEqualTo(201);
    }

    @ParameterizedTest
    @ValueSource(ints = {12, 72})
    void registersAndLogsInAtPasswordLengthBoundaries(int length) throws Exception {
        var request = new RegisterRequest(
            ACCOUNT.username(), ACCOUNT.fullName(), ACCOUNT.email(), "a".repeat(length)
        );
        assertThat(post("/api/auth/register", request).statusCode()).isEqualTo(201);
        loginSuccessfully(request);
    }

    @ParameterizedTest
    @MethodSource("blankLoginCredentials")
    void rejectsBlankLoginCredentials(LoginRequest request) throws Exception {
        assertThat(post("/api/auth/login", request).statusCode()).isEqualTo(400);
    }

    private static Stream<LoginRequest> blankLoginCredentials() {
        return Stream.of(
            new LoginRequest(" ", ACCOUNT.password()),
            new LoginRequest(ACCOUNT.username(), " ")
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/register", "/api/auth/login"})
    void rejectsMalformedJson(String path) throws Exception {
        var response = HTTP.send(jsonPostRequest(path, "{"), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(400);
    }

    @Test
    void rejectsUnauthenticatedDirectRequestToError() throws Exception {
        var response = HTTP.send(request("/error").GET().build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void rejectsWrongPasswordAndUnknownUsernameWithSameError() throws Exception {
        assertThat(post("/api/auth/register", ACCOUNT).statusCode()).isEqualTo(201);

        var wrongPassword = post("/api/auth/login", new LoginRequest(ACCOUNT.username(), "wrong-password"));
        var unknownUser = post("/api/auth/login", new LoginRequest("unknown", ACCOUNT.password()));

        assertThat(wrongPassword.statusCode()).isEqualTo(401);
        assertThat(unknownUser.statusCode()).isEqualTo(401);
        assertThat(wrongPassword.body()).isEqualTo("Invalid username or password");
        assertThat(unknownUser.body()).isEqualTo(wrongPassword.body());
    }

    @Test
    void rejectsMissingMalformedExpiredAndWronglySignedTokens() throws Exception {
        assertThat(post("/api/auth/register", ACCOUNT).statusCode()).isEqualTo(201);
        String subject = users.findByUsername(ACCOUNT.username()).orElseThrow().getId().toString();
        var keyPairGenerator = KeyPairGenerator.getInstance("RSA");
        keyPairGenerator.initialize(2048);
        var otherKeyPair = keyPairGenerator.generateKeyPair();
        var otherEncoder = new JwtConfig().jwtEncoder(
            (RSAPublicKey) otherKeyPair.getPublic(),
            (RSAPrivateKey) otherKeyPair.getPrivate()
        );

        assertThat(profile(null).statusCode()).as("missing token").isEqualTo(401);
        assertThat(profile("not-a-jwt").statusCode()).as("malformed token").isEqualTo(401);
        String expired = tokenFrom(
            jwtEncoder, EXPECTED_ISSUER, EXPECTED_AUDIENCE, subject, Instant.parse("2000-01-01T00:00:00Z")
        );
        String wrongSignature = tokenFrom(
            otherEncoder, EXPECTED_ISSUER, EXPECTED_AUDIENCE, subject, Instant.now().plusSeconds(1200)
        );
        String legacySubject = tokenFrom(
            jwtEncoder, EXPECTED_ISSUER, EXPECTED_AUDIENCE, "42", Instant.now().plusSeconds(1200)
        );
        assertThat(profile(expired).statusCode()).as("expired token").isEqualTo(401);
        assertThat(profile(wrongSignature).statusCode()).as("token signed by another key").isEqualTo(401);
        assertThat(profile(legacySubject).statusCode()).as("token with a numeric subject").isEqualTo(401);
    }

    @Test
    void rejectsTokenFromWrongIssuer() throws Exception {
        assertThat(post("/api/auth/register", ACCOUNT).statusCode()).isEqualTo(201);
        String subject = users.findByUsername(ACCOUNT.username()).orElseThrow().getId().toString();
        Instant expiresAt = Instant.now().plusSeconds(1200);
        String trusted = tokenFrom(jwtEncoder, EXPECTED_ISSUER, EXPECTED_AUDIENCE, subject, expiresAt);
        String untrusted = tokenFrom(jwtEncoder, "other_issuer", EXPECTED_AUDIENCE, subject, expiresAt);

        assertThat(profile(trusted).statusCode()).isEqualTo(200);
        assertThat(profile(untrusted).statusCode()).isEqualTo(401);
    }

    @Test
    void rejectsTokensWithWrongOrMissingAudience() throws Exception {
        assertThat(post("/api/auth/register", ACCOUNT).statusCode()).isEqualTo(201);
        String subject = users.findByUsername(ACCOUNT.username()).orElseThrow().getId().toString();
        Instant expiresAt = Instant.now().plusSeconds(1200);
        String trusted = tokenFrom(jwtEncoder, EXPECTED_ISSUER, EXPECTED_AUDIENCE, subject, expiresAt);
        String wrongAudience = tokenFrom(jwtEncoder, EXPECTED_ISSUER, List.of("other-api"), subject, expiresAt);
        String missingAudience = tokenFrom(jwtEncoder, EXPECTED_ISSUER, List.of(), subject, expiresAt);

        assertThat(profile(trusted).statusCode()).as("expected audience").isEqualTo(200);
        assertThat(profile(wrongAudience).statusCode()).as("wrong audience").isEqualTo(401);
        assertThat(profile(missingAudience).statusCode()).as("missing audience").isEqualTo(401);
    }

    @Test
    void rejectsLoginWhenAccountIsInactive() throws Exception {
        assertThat(post("/api/auth/register", ACCOUNT).statusCode()).isEqualTo(201);
        deactivateAccount();

        var response = post("/api/auth/login", new LoginRequest(ACCOUNT.username(), ACCOUNT.password()));
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).doesNotContain("accessToken");
    }

    @Test
    void rejectsExistingTokenWhenAccountBecomesInactive() throws Exception {
        assertThat(post("/api/auth/register", ACCOUNT).statusCode()).isEqualTo(201);
        TokenResponse token = loginSuccessfully(ACCOUNT);
        deactivateAccount();

        assertThat(profile(token.accessToken()).statusCode()).isEqualTo(401);
    }

    @Test
    void returnsNotFoundWhenAccountIsDeletedAfterLogin() throws Exception {
        assertThat(post("/api/auth/register", ACCOUNT).statusCode()).isEqualTo(201);
        TokenResponse token = loginSuccessfully(ACCOUNT);
        users.delete(users.findByUsername(ACCOUNT.username()).orElseThrow());

        assertThat(profile(token.accessToken()).statusCode()).isEqualTo(404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"username", "email"})
    void persistsOnlyOneOfTwoConcurrentRegistrations(String field) {
        var first = HTTP.sendAsync(postRequest("/api/auth/register", ACCOUNT), HttpResponse.BodyHandlers.ofString());
        var second = HTTP.sendAsync(
            postRequest("/api/auth/register", duplicateAccount(field)), HttpResponse.BodyHandlers.ofString()
        );

        assertThat(new int[] {first.join().statusCode(), second.join().statusCode()})
            .containsExactlyInAnyOrder(201, 409);
        assertThat(users.count()).isEqualTo(1);
    }

    private RegisterRequest duplicateAccount(String field) {
        return new RegisterRequest(
            field.equals("username") ? ACCOUNT.username() : "trader_two",
            "Other Trader",
            field.equals("email") ? ACCOUNT.email() : "other@example.test",
            "other-password"
        );
    }

    private void deactivateAccount() {
        assertThat(jdbc.update("UPDATE users SET active = false WHERE username = ?", ACCOUNT.username()))
            .isEqualTo(1);
    }

    private TokenResponse loginSuccessfully(RegisterRequest account) throws Exception {
        var response = post("/api/auth/login", new LoginRequest(account.username(), account.password()));
        assertThat(response.statusCode()).isEqualTo(200);
        var token = json.readValue(response.body(), TokenResponse.class);
        assertThat(token.accessToken()).isNotBlank();
        return token;
    }

    private String tokenFrom(
        JwtEncoder encoder, String issuer, List<String> audience, String subject, Instant expiresAt
    ) {
        var claims = JwtClaimsSet.builder()
            .issuer(issuer)
            .subject(subject)
            .issuedAt(expiresAt.minusSeconds(1200))
            .expiresAt(expiresAt);
        if (!audience.isEmpty()) {
            claims.audience(audience);
        }
        var header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    private HttpResponse<String> profile(String token) throws IOException, InterruptedException {
        var request = request("/api/users/me").GET();
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, Object body) throws IOException, InterruptedException {
        return HTTP.send(postRequest(path, body), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest postRequest(String path, Object body) {
        return jsonPostRequest(path, json.writeValueAsString(body));
    }

    private HttpRequest jsonPostRequest(String path, String body) {
        return request(path)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .timeout(Duration.ofSeconds(15));
    }
}
