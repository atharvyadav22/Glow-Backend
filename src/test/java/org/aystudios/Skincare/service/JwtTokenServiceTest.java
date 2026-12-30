package org.aystudios.Skincare.service;

import org.aystudios.Skincare.exception.auth.InvalidTokenException;
import org.aystudios.Skincare.security.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import javax.crypto.SecretKey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtTokenServiceTest {

    private static final String VALID_SECRET = "test-secret-key-that-is-at-least-32-bytes-long-for-hs256";

    private SecurityConfig securityConfig;
    private SecretKey secretKey;
    private JwtEncoder jwtEncoder;
    private JwtDecoder accessDecoder;
    private JwtTokenService jwtTokenService;

    @BeforeEach
    void setUp() {
        securityConfig = new SecurityConfig(null);
        secretKey = securityConfig.jwtSecretKey(VALID_SECRET);
        jwtEncoder = securityConfig.jwtEncoder(secretKey);
        accessDecoder = securityConfig.jwtDecoder(secretKey);
        jwtTokenService = new JwtTokenService(jwtEncoder, secretKey, 60_000, 3_600_000);
    }

    @Test
    void shortSecretFailsFastAtStartup() {
        assertThrows(IllegalStateException.class, () -> securityConfig.jwtSecretKey("too-short-secret"));
        assertThrows(IllegalStateException.class, () -> securityConfig.jwtSecretKey(""));
    }

    @Test
    void generateAndDecodeAccessToken() {
        String token = jwtTokenService.generateAccessToken(10L, "user@example.com", "USER");
        assertNotNull(token);

        Jwt decoded = accessDecoder.decode(token);
        assertEquals("user@example.com", decoded.getSubject());
        assertEquals(10L, ((Number) decoded.getClaim(JwtTokenService.USER_ID)).longValue());
        assertEquals("USER", decoded.getClaimAsString(JwtTokenService.ROLE));
        assertEquals(JwtTokenService.ACCESS, decoded.getClaimAsString(JwtTokenService.TYPE));
        assertEquals(JwtTokenService.ISSUER, decoded.getIssuer().toString());
    }

    @Test
    void refreshAndAccessTokensAreStrictlySegregated() {
        String refreshToken = jwtTokenService.generateRefreshToken(10L, "user@example.com");
        String accessToken = jwtTokenService.generateAccessToken(10L, "user@example.com", "USER");

        assertThrows(JwtValidationException.class, () -> accessDecoder.decode(refreshToken));
        assertThrows(InvalidTokenException.class, () -> jwtTokenService.validateRefreshToken(accessToken));

        Jwt validRefresh = jwtTokenService.validateRefreshToken(refreshToken);
        assertEquals(10L, jwtTokenService.extractUserId(validRefresh));
        assertEquals("user@example.com", validRefresh.getSubject());
    }

    @Test
    void expiredRefreshTokenIsRejected() throws InterruptedException {
        JwtTokenService expiringService = new JwtTokenService(jwtEncoder, secretKey, 1, 1);
        String token = expiringService.generateRefreshToken(1L, "user@example.com");

        Thread.sleep(10);
        assertThrows(InvalidTokenException.class, () -> expiringService.validateRefreshToken(token));
    }
}
