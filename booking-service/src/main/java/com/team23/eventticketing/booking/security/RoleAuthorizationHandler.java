package com.team23.eventticketing.booking.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

public class RoleAuthorizationHandler extends AuthHandler {

    private static final String ADMIN = "ADMIN";

    @Override
    public boolean handle(AuthContext ctx) {
        String requiredRole = ctx.getRequiredRole();
        if (requiredRole == null || requiredRole.isBlank()) {
            return passToNext(ctx);
        }

        String userRole = ctx.getRole();
        if (userRole == null) {
            sendError(ctx.getResponse(), HttpServletResponse.SC_FORBIDDEN,
                    "Insufficient role. Required: " + requiredRole);
            return false;
        }

        if (ADMIN.equals(userRole) || requiredRole.equals(userRole)) {
            return passToNext(ctx);
        }

        sendError(ctx.getResponse(), HttpServletResponse.SC_FORBIDDEN,
                "Insufficient role. Required: " + requiredRole);
        return false;
    }

    private void sendError(HttpServletResponse response, int status, String message) {
        try {
            response.setStatus(status);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\": \"" + message + "\"}");
        } catch (IOException ignored) {}
    }
}
