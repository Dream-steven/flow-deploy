package com.demo.cicd.api.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 生成与解析（jjwt 0.12.x）。
 */
@Service
public class JwtService {

    private final SecretKey key;
    private final long expireMinutes;

    public JwtService(@Value("${cicd.jwt.secret:dev-only-jwt-secret-change-me}") String secret,
                      @Value("${cicd.jwt.expire-minutes:120}") long expireMinutes) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireMinutes = expireMinutes;
    }

    public String generate(CurrentUser user) {
        return generate(user, expireMinutes);
    }

    public String generateRefresh(CurrentUser user) {
        return generate(user, 7 * 24 * 60L);
    }

    public long expireMinutes() {
        return expireMinutes;
    }

    private String generate(CurrentUser user, long minutes) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + minutes * 60_000L);
        return Jwts.builder()
                .subject(user.username())
                .claim("uid", String.valueOf(user.id()))
                .claim("displayName", user.displayName())
                .claim("role", user.roleCode())
                .issuedAt(now)
                .expiration(exp)
                .signWith(key)
                .compact();
    }

    public CurrentUser parse(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getPayload();
        String uidStr = claims.get("uid", String.class);
        Long uid = uidStr == null ? null : Long.valueOf(uidStr);
        return new CurrentUser(uid, claims.getSubject(),
                claims.get("displayName", String.class), claims.get("role", String.class));
    }
}
