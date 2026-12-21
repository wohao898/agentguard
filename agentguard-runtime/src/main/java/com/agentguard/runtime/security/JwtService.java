package com.agentguard.runtime.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/**
 * JWT 签发与校验（HS256）。与网关共用同一密钥与信任链：
 * 网关验签 + 黑名单校验后注入 X-User-Id，运行时再次验签，双重防线。
 */
@Service
public class JwtService {

    private final SecretKey key;
    private final long ttlSeconds;

    public JwtService(@Value("${agentguard.jwt-secret}") String secret,
                      @Value("${agentguard.jwt-ttl-seconds:7200}") long ttlSeconds) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.ttlSeconds = ttlSeconds;
    }

    public record IssuedToken(String token, String jti, long userId, Instant expiresAt) {
    }

    public IssuedToken issue(long userId) {
        String jti = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Instant expires = now.plus(Duration.ofSeconds(ttlSeconds));
        String token = Jwts.builder()
                .subject(String.valueOf(userId))
                .id(jti)
                .claim("uid", userId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expires))
                .signWith(key)
                .compact();
        return new IssuedToken(token, jti, userId, expires);
    }

    /** 校验并解出 userId；签名或格式非法返回 empty（access 类型由签发保证，不含 type 声明）。 */
    public Optional<Long> verify(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token).getPayload();
            if (claims.get("uid") instanceof Number number) {
                return Optional.of(number.longValue());
            }
            return Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    public Optional<String> jtiOf(String token) {
        try {
            return Optional.ofNullable(Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token).getPayload().getId());
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
