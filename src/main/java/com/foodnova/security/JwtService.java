package com.foodnova.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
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

@Service
public class JwtService {
    private final SecretKey key;
    private final Duration ttl;

    public JwtService(@Value("${foodnova.jwt.secret}") String secret,
                      @Value("${foodnova.jwt.ttl-hours:12}") long ttlHours) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalStateException("foodnova.jwt.secret must be at least 32 bytes");
        this.key = Keys.hmacShaKeyFor(bytes);
        this.ttl = Duration.ofHours(ttlHours);
    }

    public String issue(AuthUser u) {
        Instant now = Instant.now();
        var b = Jwts.builder()
                .subject(u.isGuest() ? "g:" + u.guestId() : "u:" + u.userId())
                .claim("role", u.role())
                .claim("name", u.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(u.isGuest() ? Duration.ofDays(30) : ttl)));
        if (u.canteenId() != null) b.claim("canteen", u.canteenId());
        return b.signWith(key).compact();
    }

    public Optional<AuthUser> parse(String token) {
        try {
            Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            String sub = c.getSubject();
            String role = c.get("role", String.class);
            Number canteen = c.get("canteen", Number.class);
            String name = c.get("name", String.class);
            Long canteenId = canteen == null ? null : canteen.longValue();
            if (sub.startsWith("g:")) return Optional.of(new AuthUser(null, sub.substring(2), role, canteenId, name));
            if (sub.startsWith("u:")) return Optional.of(new AuthUser(Long.parseLong(sub.substring(2)), null, role, canteenId, name));
            return Optional.empty();
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
