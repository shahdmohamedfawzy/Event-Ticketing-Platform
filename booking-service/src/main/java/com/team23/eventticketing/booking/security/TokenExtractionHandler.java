package com.team23.eventticketing.booking.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

public class TokenExtractionHandler extends AuthHandler {

    @Override
    public boolean handle(AuthContext ctx) {
        String header = ctx.getRequest().getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            sendError(ctx.getResponse(), HttpServletResponse.SC_UNAUTHORIZED, "Missing or malformed Authorization header");
            return false;
        }
        ctx.setToken(header.substring(7));
        return passToNext(ctx);
    }

    private void sendError(HttpServletResponse response, int status, String message) {
        try {
            response.setStatus(status);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\": \"" + message + "\"}");
        } catch (IOException ignored) {}
    }
}
