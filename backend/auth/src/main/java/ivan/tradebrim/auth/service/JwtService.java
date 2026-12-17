package ivan.tradebrim.auth.service;

import ivan.tradebrim.auth.domain.UserPrincipal;
import ivan.tradebrim.auth.exception.authorization.UnauthorizedException;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final String issuer;
    private final String audience;

    @Getter
    private final long expirationSeconds;

    public JwtService(
        @Value("${app.jwt.issuer}") String issuer,
        @Value("${app.jwt.audience}") String audience,
        @Value("${app.jwt.expiration-seconds:1200}") long expirationSeconds,
        JwtEncoder jwtEncoder
    ) {
        this.jwtEncoder = jwtEncoder;
        this.issuer = issuer;
        this.audience = audience;
        this.expirationSeconds = expirationSeconds;
    }

    public String generateToken(Authentication authentication) {

        var principal = (UserPrincipal) authentication.getPrincipal();
        if (principal == null) {
            throw new UnauthorizedException("Invalid username or password");
        }

        Instant now = Instant.now();

        var claims = JwtClaimsSet.builder()
            .issuer(issuer)
            .audience(List.of(audience))
            .subject(Long.toString(principal.getId()))
            .claim("role", principal.getRole().name())
            .issuedAt(now)
            .expiresAt(now.plusSeconds(expirationSeconds))
            .build();

        var header = JwsHeader
            .with(SignatureAlgorithm.RS256)
            .build();

        return jwtEncoder.encode(
            JwtEncoderParameters.from(header, claims)
        ).getTokenValue();
    }

}
