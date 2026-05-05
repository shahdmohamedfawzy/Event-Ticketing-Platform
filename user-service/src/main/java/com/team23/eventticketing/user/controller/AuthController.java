package com.team23.eventticketing.user.controller;

import com.team23.eventticketing.user.dto.AuthResponse;
import com.team23.eventticketing.user.dto.LoginRequest;
import com.team23.eventticketing.user.dto.LoginResponse;
import com.team23.eventticketing.user.dto.RegisterUserRequest;
import com.team23.eventticketing.user.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody RegisterUserRequest request) {
        System.out.println("AUTH CONTROLLER REGISTER HIT");
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest request) {
        System.out.println("AUTH CONTROLLER LOGIN HIT");
        return ResponseEntity.ok(authService.login(request));
    }
}