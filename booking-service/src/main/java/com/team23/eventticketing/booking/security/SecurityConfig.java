package com.team23.eventticketing.booking.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtService jwtService;

    public SecurityConfig(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/**").permitAll()
                        .requestMatchers("/api/bookings/health", "/health").permitAll()
                        .requestMatchers("/error").permitAll()

                        // M3 internal Feign endpoints called by user-service
                        .requestMatchers(
                                "/api/bookings/user/*/summary",
                                "/api/bookings/user/*/active-count",
                                "/api/bookings/user/*/count",
                                "/api/bookings/user/*/total"
                        ).permitAll()

                        // M3 internal Feign endpoints called by event/sales services
                        .requestMatchers(
                                "/api/bookings/event/*/revenue",
                                "/api/bookings/event/*/active-count",
                                "/api/bookings/*/items"
                        ).permitAll()

                        .anyRequest().authenticated()
                )
                .addFilterBefore(
                        new JwtAuthenticationFilter(jwtService),
                        UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}