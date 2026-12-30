package org.aystudios.Skincare.service;

import org.aystudios.Skincare.exception.auth.InvalidTokenException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;

@Service
public class JwtTokenService {

    public static final String ISSUER = "https://glow.aystudios.org";
    public static final String TYPE = "type";
    public static final String ROLE = "role";
    public static final String USER_ID = "userId";

    public static final String ACCESS = "access";
    public static final String REFRESH = "refresh";

    private final JwtEncoder jwtEncoder;
    private final JwtDecoder refreshDecoder;
    private final long accessExpiry;
    private final long refreshExpiry;

    public JwtTokenService(
            JwtEncoder jwtEncoder,
            SecretKey jwtSecretKey,
            @Value("${jwt.access-expiry:900000}") long accessExpiry,
            @Value("${jwt.refresh-expiry:604800000}") long refreshExpiry
    ) {
        this.jwtEncoder = jwtEncoder;
        this.accessExpiry = accessExpiry;
        this.refreshExpiry = refreshExpiry;

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(ISSUER),
                new JwtClaimValidator<String>(TYPE, REFRESH::equals)
        );
        decoder.setJwtValidator(validator);
        this.refreshDecoder = decoder;
    }

    public String generateAccessToken(Long userId, String email, String role) {
        return buildToken(userId, email, role, ACCESS, accessExpiry);
    }

    public String generateRefreshToken(Long userId, String email) {
        return buildToken(userId, email, null, REFRESH, refreshExpiry);
    }

    private String buildToken(Long userId, String email, String role, String type, long expiryMillis) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .issuedAt(now)
                .expiresAt(now.plusMillis(expiryMillis))
                .subject(email)
                .claim(USER_ID, userId)
                .claim(TYPE, type);

        if (role != null) {
            claims.claim(ROLE, role);
        }

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    public Jwt validateRefreshToken(String token) {
        try {
            return refreshDecoder.decode(token);
        } catch (JwtException ex) {
            throw new InvalidTokenException();
        }
    }

    public Long extractUserId(Jwt jwt) {
        Number userId = jwt.getClaim(USER_ID);
        if (userId == null) {
            throw new InvalidTokenException();
        }
        return userId.longValue();
    }

    public long getAccessTokenExpiry() {
        return accessExpiry;
    }

    public long getRefreshTokenExpiry() {
        return refreshExpiry;
    }
}
