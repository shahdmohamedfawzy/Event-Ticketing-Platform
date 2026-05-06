package com.team23.eventticketing.booking.security;

public class JwtConfigurationManager {

    private static volatile JwtConfigurationManager instance;

    private final String secretKey;
    private final long expirationMs;

    private JwtConfigurationManager() {
        String secret = System.getenv("JWT_SECRET");
        String expiration = System.getenv("JWT_EXPIRATION_MS");
        this.secretKey = (secret != null && !secret.isBlank())
                ? secret
                : "bXlTdXBlclNlY3JldEtleUZvckpXVEF1dGgxMjM0NTY=";
        this.expirationMs = (expiration != null && !expiration.isBlank())
                ? Long.parseLong(expiration)
                : 86400000L;
    }

    public static JwtConfigurationManager getInstance() {
        if (instance == null) {
            synchronized (JwtConfigurationManager.class) {
                if (instance == null) {
                    instance = new JwtConfigurationManager();
                }
            }
        }
        return instance;
    }

    public String getSecretKey() { return secretKey; }
    public long getExpirationMs() { return expirationMs; }
}
