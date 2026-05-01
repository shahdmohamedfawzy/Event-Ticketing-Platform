package com.team23.eventticketing.user.service;

import com.team23.eventticketing.user.dto.LoginRequest;
import com.team23.eventticketing.user.dto.LoginResponse;
import com.team23.eventticketing.user.model.User;
import com.team23.eventticketing.user.observer.MongoEventLogger;
import com.team23.eventticketing.user.repository.UserRepository;
import com.team23.eventticketing.user.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Map;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final MongoEventLogger mongoEventLogger;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            MongoEventLogger mongoEventLogger) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.mongoEventLogger = mongoEventLogger;
    }

    public LoginResponse login(LoginRequest request) {
        if (request == null || request.getEmail() == null || request.getPassword() == null) {
            throw invalidCredentials();
        }

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(this::invalidCredentials);

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw invalidCredentials();
        }

        mongoEventLogger.onEvent("LOGGED_IN", Map.of(
                "userId", user.getId(),
                "timestamp", LocalDateTime.now()
        ));

        String token = jwtService.generateToken(user.getEmail(), user.getId(), user.getRole().name());
        return new LoginResponse(token, jwtService.getExpirationMs());
    }

    private ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
    }
}
