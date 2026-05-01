package com.team23.eventticketing.user.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtService jwtService;
    private final JdbcTemplate jdbcTemplate;

    public SecurityConfig(JwtService jwtService, JdbcTemplate jdbcTemplate) {
        this.jwtService = jwtService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            //.authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers("/actuator/health", "/actuator/**").permitAll()
                .requestMatchers("/api/users/health", "/health").permitAll()
                .requestMatchers(HttpMethod.PUT, "/api/users/*/role").hasRole("ADMIN")
                .anyRequest().authenticated()
            //)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers("/actuator/health", "/actuator/**").permitAll()
                .requestMatchers("/api/users/health", "/health").permitAll()
                .requestMatchers("/api/test-cache/**").permitAll()                    // ADD THIS LINE
                .requestMatchers(HttpMethod.PUT, "/api/users/*/role").hasRole("ADMIN")
                  .anyRequest().authenticated()
)
            .addFilterBefore(
                new JwtAuthenticationFilter(jwtService, jdbcTemplate),
                UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
