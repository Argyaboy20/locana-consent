package com.locana.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtTokenProvider {

    private final SecretKey key;
    private final Duration validity;

    public JwtTokenProvider(@Value("${locana.jwt.secret}") String secret,
                             @Value("${locana.jwt.validity-minutes:1440}") long validityMinutes) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes());
        this.validity = Duration.ofMinutes(validityMinutes);
    }

    public String generate(UUID userId, String username) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + validity.toMillis());
        return Jwts.builder()
                .subject(userId.toString())
                .claim("username", username)
                .issuedAt(now)
                .expiration(exp)
                .signWith(key)
                .compact();
    }

    public UUID validateAndGetUserId(String token) {
        var claims = Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getPayload();
        return UUID.fromString(claims.getSubject());
    }
}
