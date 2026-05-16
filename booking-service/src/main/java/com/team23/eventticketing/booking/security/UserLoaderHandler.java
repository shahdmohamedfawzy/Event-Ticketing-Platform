package com.team23.eventticketing.booking.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

public class UserLoaderHandler extends AuthHandler {

    @Override
    public boolean handle(AuthContext ctx) {

        if (ctx.getEmail() == null || ctx.getEmail().isBlank()) {
            sendError(ctx.getResponse(), HttpServletResponse.SC_UNAUTHORIZED, "User not found");
            return false;
        }
        if (ctx.getUserId() == null) {
            sendError(ctx.getResponse(), HttpServletResponse.SC_UNAUTHORIZED, "User not found");
            return false;
        }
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