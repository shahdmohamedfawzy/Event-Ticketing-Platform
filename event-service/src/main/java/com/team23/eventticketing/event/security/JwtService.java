package com.team23.eventticketing.event.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.util.Base64;
import java.util.Date;

@Service
public class JwtService {
    private final Key signingKey;
    private final long expirationMs;

    public JwtService() {
        JwtConfigurationManager config = JwtConfigurationManager.getInstance();
        byte[] keyBytes = Base64.getDecoder().decode(config.getSecretKey());
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.expirationMs = config.getExpirationMs();
    }

    public String generateToken(String email, Long userId, String role) {
        return Jwts.builder()
                .setSubject(email)
                .claim("uid", userId)
                .claim("role", role)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + expirationMs))
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
    }

    public Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    public String extractEmail(String token) { return extractAllClaims(token).getSubject(); }
    public Long extractUserId(String token) { return extractAllClaims(token).get("uid", Long.class); }
    public String extractRole(String token) { return extractAllClaims(token).get("role", String.class); }

    public boolean isTokenValid(String token) {
        try { extractAllClaims(token); return true; }
        catch (JwtException | IllegalArgumentException e) { return false; }
    }
    @jakarta.annotation.PostConstruct
    public void printTestTokenOnStartup() {
        // This generates a 100% valid Admin token for your new user!
        String testToken = this.generateToken("admin@example.com", 1L, "ADMIN");
        System.out.println("\n\n==========================================================");
        System.out.println(" 🎟️ YOUR BEARER TOKEN 🎟️");
        System.out.println("Bearer " + testToken);
        System.out.println("==========================================================\n\n");
    }

    public long getExpirationMs() { return expirationMs; }
}
