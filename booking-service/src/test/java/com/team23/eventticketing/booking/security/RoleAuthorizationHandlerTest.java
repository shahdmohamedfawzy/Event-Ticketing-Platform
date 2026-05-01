package com.team23.eventticketing.booking.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RoleAuthorizationHandlerTest {

    private RoleAuthorizationHandler handler;
    private RecordingNext next;
    private HttpServletRequest request;
    private HttpServletResponse response;
    private StringWriter responseBody;

    @BeforeEach
    void setUp() throws Exception {
        handler = new RoleAuthorizationHandler();
        next = new RecordingNext();
        handler.setNext(next);

        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        responseBody = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(responseBody));
    }

    @Test
    void nullRequiredRolePassesThroughForAttendee() {
        AuthContext ctx = new AuthContext(request, response);
        ctx.setRole("ATTENDEE");
        // requiredRole left null -> USER-level default per §5.3

        boolean result = handler.handle(ctx);

        assertTrue(result, "USER-level endpoints must pass for any authenticated user");
        assertTrue(next.wasCalled, "next handler should have been called");
        verify(response, never()).setStatus(HttpServletResponse.SC_FORBIDDEN);
    }

    @Test
    void blankRequiredRolePassesThroughForAttendee() {
        AuthContext ctx = new AuthContext(request, response);
        ctx.setRole("ATTENDEE");
        ctx.setRequiredRole("   ");

        boolean result = handler.handle(ctx);

        assertTrue(result);
        assertTrue(next.wasCalled);
    }

    @Test
    void adminRequiredAndAdminUserPasses() {
        AuthContext ctx = new AuthContext(request, response);
        ctx.setRole("ADMIN");
        ctx.setRequiredRole("ADMIN");

        boolean result = handler.handle(ctx);

        assertTrue(result);
        assertTrue(next.wasCalled);
        verify(response, never()).setStatus(HttpServletResponse.SC_FORBIDDEN);
    }

    @Test
    void adminRequiredButAttendeeUserGets403AndShortCircuits() {
        AuthContext ctx = new AuthContext(request, response);
        ctx.setRole("ATTENDEE");
        ctx.setRequiredRole("ADMIN");

        boolean result = handler.handle(ctx);

        assertFalse(result, "insufficient role must short-circuit the chain");
        assertFalse(next.wasCalled, "chain must not pass through on failure");
        verify(response).setStatus(HttpServletResponse.SC_FORBIDDEN);
        verify(response).setContentType("application/json");
        assertEquals("{\"error\": \"Insufficient role. Required: ADMIN\"}", responseBody.toString());
    }

    @Test
    void adminUserBypassesAttendeeRequirement() {
        // §5.3: ADMIN can do everything ATTENDEE can do.
        AuthContext ctx = new AuthContext(request, response);
        ctx.setRole("ADMIN");
        ctx.setRequiredRole("ATTENDEE");

        boolean result = handler.handle(ctx);

        assertTrue(result, "ADMIN must satisfy any non-ADMIN role requirement (§5.3 superset)");
        assertTrue(next.wasCalled);
    }

    @Test
    void exactRoleMatchPasses() {
        AuthContext ctx = new AuthContext(request, response);
        ctx.setRole("ATTENDEE");
        ctx.setRequiredRole("ATTENDEE");

        boolean result = handler.handle(ctx);

        assertTrue(result);
        assertTrue(next.wasCalled);
    }

    @Test
    void nullUserRoleWithRequiredRoleGets403() {
        // Defensive: should not happen in production (SignatureValidationHandler always sets role
        // before this handler runs), but the handler must not NPE if the chain is misconfigured.
        AuthContext ctx = new AuthContext(request, response);
        ctx.setRequiredRole("ADMIN");

        boolean result = handler.handle(ctx);

        assertFalse(result);
        assertFalse(next.wasCalled);
        verify(response).setStatus(HttpServletResponse.SC_FORBIDDEN);
    }

    private static final class RecordingNext extends AuthHandler {
        boolean wasCalled = false;

        @Override
        public boolean handle(AuthContext ctx) {
            wasCalled = true;
            return true;
        }
    }
}
