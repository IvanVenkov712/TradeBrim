package ivan.tradebrim.auth.service;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;

@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;

    @Getter
    private final long  expirationSeconds;

    public JwtService(
        @Value("${app.jwt.expiration-seconds:1200}") long expirationSeconds,
        JwtEncoder jwtEncoder, RSAPrivateKey privateKey, RSAPublicKey publicKey
    ) {
        this.jwtEncoder = jwtEncoder;
        this.expirationSeconds = expirationSeconds;
    }

    public String generateToken(Authentication authentication) {

        Instant now = Instant.now();

        var claims = JwtClaimsSet.builder()
            .issuer("trade_brim")
            .subject(authentication.getName())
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