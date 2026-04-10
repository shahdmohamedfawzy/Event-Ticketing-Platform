package com.team23.eventticketing.user.controller;

import com.team23.eventticketing.user.dto.FavoriteVenueDTO;
import com.team23.eventticketing.user.dto.TopAttendeeDTO;
import com.team23.eventticketing.user.dto.UserBookingSummaryDTO;
import com.team23.eventticketing.user.dto.UserProfileDTO;
import com.team23.eventticketing.user.model.User;
import com.team23.eventticketing.user.service.UserService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }


    @GetMapping("/preferences/search")
    public ResponseEntity<List<User>> searchUsersByPreference(
            @RequestParam(required = false) String key,
            @RequestParam(required = false) String value) {

        List<User> users = userService.searchUsersByPreference(key, value);

        return ResponseEntity.ok(users);
    }

    @PostMapping
    public ResponseEntity<User> createUser(@RequestBody User user) {
        User created = userService.createUser(user);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<User> getUserById(@PathVariable Long id) {
        User user = userService.getUserById(id);
        return ResponseEntity.ok(user);
    }

    @GetMapping
    public ResponseEntity<List<User>> getAllUsers() {
        List<User> users = userService.getAllUsers();
        return ResponseEntity.ok(users);
    }

    @PutMapping("/{id}")
    public ResponseEntity<User> updateUser(@PathVariable Long id, @RequestBody User user) {
        User updated = userService.updateUser(id, user);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{userId}/venues/{venueId}/default")
    public ResponseEntity<User> setDefaultFavoriteVenue(
            @PathVariable Long userId,
            @PathVariable Long venueId) {

        User updatedUser = userService.setDefaultFavoriteVenue(userId, venueId);
        return ResponseEntity.ok(updatedUser);
    }

    @GetMapping("/{id}/booking-summary")
    public ResponseEntity<UserBookingSummaryDTO> getUserBookingSummary(@PathVariable Long id) {
        UserBookingSummaryDTO summary = userService.getUserBookingSummary(id);
        return ResponseEntity.ok(summary);
    }

    @PutMapping("/{id}/deactivate")
    public ResponseEntity<User> deactivateUser(@PathVariable Long id) {
        User deactivated = userService.deactivateUser(id);
        return ResponseEntity.ok(deactivated);
    }

    @PutMapping("/{id}/preferences")
    public ResponseEntity<User> updateUserPreferences(@PathVariable Long id, @RequestBody Map<String, Object> preferences) {
        User updated = userService.updateUserPreferences(id, preferences);
        return ResponseEntity.ok(updated);
    }

    @GetMapping("/reports/top-attendees")
    public ResponseEntity<List<TopAttendeeDTO>> getTopAttendees(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam int limit) {
        List<TopAttendeeDTO> result = userService.getTopAttendees(startDate, endDate, limit);
        return ResponseEntity.ok(result);
    }
    @PostMapping("/{id}/favorite-venues")
    public ResponseEntity<FavoriteVenueDTO> addFavoriteVenue(
            @PathVariable Long id,
            @RequestBody FavoriteVenueDTO dto) {

        FavoriteVenueDTO savedVenue = userService.addFavoriteVenue(id, dto);

        return ResponseEntity.status(HttpStatus.CREATED).body(savedVenue);
    }
    @GetMapping("/{id}/profile")
    public ResponseEntity<UserProfileDTO> getUserProfile(@PathVariable Long id) {

        UserProfileDTO dto = userService.getUserProfile(id);
        return ResponseEntity.ok(dto);
    }
}
