package com.team23.eventticketing.user.service;

import com.team23.eventticketing.contracts.events.UserRegisteredEvent;
import com.team23.eventticketing.user.dto.AuthResponse;
import com.team23.eventticketing.user.dto.LoginRequest;
import com.team23.eventticketing.user.dto.LoginResponse;
import com.team23.eventticketing.user.dto.RegisterUserRequest;
import com.team23.eventticketing.user.messaging.UserEventPublisher;
import com.team23.eventticketing.user.model.User;
import com.team23.eventticketing.user.model.UserRole;
import com.team23.eventticketing.user.model.UserStatus;
import com.team23.eventticketing.user.observer.EntityObserver;
import com.team23.eventticketing.user.repository.UserRepository;
import com.team23.eventticketing.user.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Map;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EntityObserver eventLogger;
    private final UserEventPublisher userEventPublisher;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            EntityObserver eventLogger,
            UserEventPublisher userEventPublisher
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.eventLogger = eventLogger;
        this.userEventPublisher = userEventPublisher;
    }

    @Transactional
    public AuthResponse register(RegisterUserRequest request) {
        validateRegisterRequest(request);

        String email = request.getEmail().trim();
        String phone = request.getPhone().trim();

        if (userRepository.existsByEmail(email) || userRepository.existsByPhone(phone)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Email or phone is already registered"
            );
        }

        User user = new User();
        user.setName(request.getName().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setPhone(phone);
        user.setRole(UserRole.ATTENDEE);
        user.setStatus(UserStatus.ACTIVE);

        User savedUser = userRepository.save(user);

        /*
         * M3 RabbitMQ event publication
         * MUST happen AFTER successful DB save
         */
        userEventPublisher.publishUserRegistered(
                new UserRegisteredEvent(
                        savedUser.getId(),
                        savedUser.getEmail(),
                        savedUser.getRole().name()
                )
        );

        /*
         * Existing Mongo observer logging from M2
         */
        eventLogger.onEvent(
                "REGISTERED",
                Map.of("userId", savedUser.getId())
        );

        String token = jwtService.generateToken(
                savedUser.getEmail(),
                savedUser.getId(),
                savedUser.getRole().name()
        );

        return new AuthResponse(token, jwtService.getExpirationMs());
    }

    public LoginResponse login(LoginRequest request) {
        if (request == null
                || request.getEmail() == null
                || request.getPassword() == null) {
            throw invalidCredentials();
        }

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(this::invalidCredentials);

        if (!passwordEncoder.matches(
                request.getPassword(),
                user.getPassword()
        )) {
            throw invalidCredentials();
        }

        eventLogger.onEvent(
                "LOGGED_IN",
                Map.of(
                        "userId", user.getId(),
                        "timestamp", LocalDateTime.now()
                )
        );

        String token = jwtService.generateToken(
                user.getEmail(),
                user.getId(),
                user.getRole().name()
        );

        return new LoginResponse(token, jwtService.getExpirationMs());
    }

    private void validateRegisterRequest(RegisterUserRequest request) {
        if (request == null
                || isBlank(request.getName())
                || isBlank(request.getEmail())
                || isBlank(request.getPassword())
                || isBlank(request.getPhone())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Name, email, password, and phone must not be blank"
            );
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid credentials"
        );
    }
}