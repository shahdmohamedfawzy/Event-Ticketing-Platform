package com.team23.eventticketing.booking.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();

        return path.startsWith("/actuator")
                || path.equals("/health")
                || path.equals("/api/bookings/health")

                // M3 internal Feign endpoints called by user-service
                || path.matches("^/api/bookings/user/[^/]+/summary$")
                || path.matches("^/api/bookings/user/[^/]+/active-count$")
                || path.matches("^/api/bookings/user/[^/]+/count$")
                || path.matches("^/api/bookings/user/[^/]+/total$")

                // M3 internal Feign endpoints called by event/sales services
                || path.matches("^/api/bookings/event/[^/]+/revenue$")
                || path.matches("^/api/bookings/event/[^/]+/active-count$")

                // S5-F10 tier analytics GET only — POST is the user-facing S3-F8 write and needs JWT
                || ("GET".equals(method) && path.matches("^/api/bookings/[^/]+/items$"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        AuthHandler tokenHandler     = new TokenExtractionHandler();
        AuthHandler signatureHandler = new SignatureValidationHandler(jwtService);
        AuthHandler userLoader       = new UserLoaderHandler();
        AuthHandler roleHandler      = new RoleAuthorizationHandler();

        tokenHandler.setNext(signatureHandler).setNext(userLoader).setNext(roleHandler);

        AuthContext ctx = new AuthContext(request, response);
        boolean passed = tokenHandler.handle(ctx);
        if (!passed) return;

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        ctx.getEmail(),
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + ctx.getRole()))
                );

        SecurityContextHolder.getContext().setAuthentication(authentication);
        filterChain.doFilter(request, response);
    }
}