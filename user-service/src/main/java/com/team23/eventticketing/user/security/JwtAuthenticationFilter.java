package com.team23.eventticketing.user.security;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final JdbcTemplate jdbcTemplate;
    public JwtAuthenticationFilter(JwtService jwtService, JdbcTemplate jdbcTemplate) {
        this.jwtService = jwtService;
        this.jdbcTemplate = jdbcTemplate;
    }
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        String requestUri = request.getRequestURI();
        String method = request.getMethod();

        System.out.println("JWT FILTER CHECK => method=" + method
                + ", servletPath=" + servletPath
                + ", requestURI=" + requestUri);

        return servletPath.startsWith("/api/auth/")
                || servletPath.startsWith("/actuator")
                || servletPath.equals("/health")
                || servletPath.equals("/api/users/health")|| servletPath.equals("/error");
    }
    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {
        AuthHandler tokenHandler     = new TokenExtractionHandler();
        AuthHandler signatureHandler = new SignatureValidationHandler(jwtService);
        AuthHandler userLoader       = new UserLoaderHandler(jdbcTemplate);
        AuthHandler roleHandler      = new RoleAuthorizationHandler();
        tokenHandler.setNext(signatureHandler).setNext(userLoader).setNext(roleHandler);
        AuthContext ctx = new AuthContext(request, response);
        boolean passed = tokenHandler.handle(ctx);
        if (!passed) return;
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        ctx.getEmail(), null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + ctx.getRole())));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        filterChain.doFilter(request, response);
    }
}
