package com.vetmanager.security;

import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile("mysql")
class AccessTokens {

    private static final String ISSUER = "vetmanager";
    private static final String AUDIENCE = "vetmanager-api";
    private final String keyId;
    private final String previousId;
    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder current;
    private final NimbusJwtDecoder previous;
    private final Duration lifetime;

    AccessTokens(@Value("${VET_JWT_KEY}") String secret,
            @Value("${VET_JWT_KEY_ID:current}") String keyId,
            @Value("${VET_JWT_PREVIOUS_KEY:}") String previousSecret,
            @Value("${VET_JWT_PREVIOUS_KEY_ID:}") String previousId,
            @Value("${vet.auth.access-lifetime:PT5M}") Duration lifetime) {
        this.keyId = keyId;
        this.previousId = previousId;
        if (keyId.isBlank() || previousSecret.isBlank() != previousId.isBlank()
                || keyId.equals(previousId) || lifetime.isNegative() || lifetime.isZero()
                || lifetime.compareTo(Duration.ofMinutes(5)) > 0) {
            throw new IllegalArgumentException("Configuración de firma JWT inválida.");
        }
        this.lifetime = lifetime;
        SecretKey key = key(secret);
        encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(
                new JWKSet(new OctetSequenceKey.Builder(key.getEncoded()).keyID(keyId).build())));
        current = decoder(key);
        previous = previousSecret.isBlank() ? null : decoder(key(previousSecret));
    }

    Jwt issue(long userId, long sessionId, Instant sessionExpiry) {
        Instant now = Instant.now();
        Instant expiry = now.plus(lifetime);
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).keyId(keyId).build(),
                JwtClaimsSet.builder().issuer(ISSUER).audience(List.of(AUDIENCE))
                        .subject(Long.toString(userId)).claim("sid", Long.toString(sessionId))
                        .issuedAt(now).expiresAt(expiry.isBefore(sessionExpiry) ? expiry : sessionExpiry).build()));
    }

    Jwt decode(String token) {
        try {
            String id = SignedJWT.parse(token).getHeader().getKeyID();
            if (keyId.equals(id)) {
                return current.decode(token);
            }
            if (previous != null && previousId.equals(id)) {
                return previous.decode(token);
            }
        } catch (ParseException ignored) {
            // The response must not include token material.
        }
        throw new BadJwtException("JWT inválido.");
    }

    private static NimbusJwtDecoder decoder(SecretKey key) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtIssuerValidator(ISSUER),
                new JwtTimestampValidator(Duration.ZERO),
                jwt -> jwt.getExpiresAt() != null && jwt.getAudience() != null && jwt.getAudience().contains(AUDIENCE)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"))));
        return decoder;
    }

    private static SecretKey key(String base64) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException ignored) {
            throw new IllegalArgumentException("La clave JWT debe estar en Base64.");
        }
        if (bytes.length < 32) {
            throw new IllegalArgumentException("La clave JWT requiere al menos 32 bytes aleatorios.");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}
