package com.team23.eventticketing.booking.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

public class RoleAuthorizationHandler extends AuthHandler {

    @Override
    public boolean handle(AuthContext ctx) {
        return passToNext(ctx);
    }

    public boolean handleWithRole(AuthContext ctx, String requiredRole) {
        if (requiredRole == null || requiredRole.isBlank()) return passToNext(ctx);
        if (!requiredRole.equals(ctx.getRole())) {
            sendError(ctx.getResponse(), HttpServletResponse.SC_FORBIDDEN,
                    "Insufficient role. Required: " + requiredRole);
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
