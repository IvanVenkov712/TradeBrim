package ivan.tradebrim.auth.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.io.IOException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.regex.Pattern;

@Configuration
public class JwtConfig {
    private static final Pattern UUID_SUBJECT = Pattern.compile(
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
    );

    @Bean
    public RSAPrivateKey privateKey(
        @Value("${app.jwt.private-key-path}") Resource resource
    ) throws IOException {
        try (var stream = resource.getInputStream()) {
            return RsaKeyConverters.pkcs8().convert(stream);
        }
    }

    @Bean
    public RSAPublicKey publicKey(
        @Value("${app.jwt.public-key-path}") Resource resource
    ) throws IOException {
        try (var stream = resource.getInputStream()) {
            return RsaKeyConverters.x509().convert(stream);
        }
    }

    @Bean
    public JwtEncoder jwtEncoder(
        RSAPublicKey publicKey,
        RSAPrivateKey privateKey) {

        return NimbusJwtEncoder
            .withKeyPair(publicKey, privateKey)
            .build();
    }

    @Bean
    public JwtDecoder jwtDecoder(
        RSAPublicKey publicKey,
        @Value("${app.jwt.issuer}") String issuer,
        @Value("${app.jwt.audience}") String audience
    ) {
        var decoder = NimbusJwtDecoder
            .withPublicKey(publicKey)
            .signatureAlgorithm(SignatureAlgorithm.RS256)
            .build();

        decoder.setJwtValidator(
            JwtValidators.createDefaultWithValidators(
                new JwtIssuerValidator(issuer),
                new JwtAudienceValidator(audience),
                new JwtClaimValidator<String>(
                    JwtClaimNames.SUB, subject -> subject != null && UUID_SUBJECT.matcher(subject).matches()
                )
            )
        );

        return decoder;
    }
}
