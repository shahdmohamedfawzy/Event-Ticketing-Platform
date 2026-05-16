package com.team23.eventticketing.user.controller;
import com.team23.eventticketing.user.dto.*;
import com.team23.eventticketing.user.model.FavoriteVenue;
import com.team23.eventticketing.user.dto.TopAttendeeDTO;
import com.team23.eventticketing.user.model.User;
import com.team23.eventticketing.user.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
@Service
public class UserController {

    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    //GET Request for S1-F5 Filter Users by Preference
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
    public ResponseEntity<User> getUserById(@PathVariable Long id, HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        User user = userService.getUserByIdWithOwnerCheck(id, authHeader);
        return ResponseEntity.ok(user);
    }

    @PutMapping("/{id}")
    public ResponseEntity<User> updateUser(@PathVariable Long id, @RequestBody User user, HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        User updated = userService.updateUserWithOwnerCheck(id, user, authHeader);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id, HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        userService.deleteUserWithOwnerCheck(id, authHeader);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<List<User>> getAllUsers() {
        List<User> users = userService.getAllUsers();
        return ResponseEntity.ok(users);
    }


    //PUT request for S1-F7 Set Default Favorite Venue
    @PutMapping("/{userId}/venues/{venueId}/default")
    public ResponseEntity<User> setDefaultFavoriteVenue(
            @PathVariable("userId") Long userId,
            @PathVariable("venueId") Long venueId) {
        User updatedUser = userService.setDefaultFavoriteVenue(userId, venueId);
        return ResponseEntity.ok(updatedUser);
    }

    //GET request for S1-F3 get booking Summary
    @GetMapping("/{id}/booking-summary")
    public ResponseEntity<UserBookingSummaryDTO> getUserBookingSummary(@PathVariable Long id) {
        log.info("Entering getUserBookingSummary with userId={}", id);
        UserBookingSummaryDTO summary = userService.getUserBookingSummary(id);
        log.info("Exiting getUserBookingSummary with userId={}", id);
        return ResponseEntity.ok(summary);
    }

    @PutMapping("/{id}/deactivate")
    public ResponseEntity<User> deactivateUser(@PathVariable Long id) {
        log.info("Entering deactivateUser with userId={}", id);
        User deactivated = userService.deactivateUser(id);
        log.info("Exiting deactivateUser with userId={}", id);
        return ResponseEntity.ok(deactivated);
    }

    @PutMapping("/{id}/preferences")
    public ResponseEntity<User> updateUserPreferences(@PathVariable Long id, @RequestBody Map<String, Object> preferences) {
        User updated = userService.updateUserPreferences(id, preferences);
        return ResponseEntity.ok(updated);
    }

    @GetMapping("/reports/top-attendees")
    public ResponseEntity<List<TopAttendeeDTO>> getTopAttendees(
            @RequestParam String startDate,
            @RequestParam String endDate,
            @RequestParam(defaultValue = "10") int limit) {
        log.info("Entering getTopAttendees with startDate={}, endDate={}, limit={}", startDate, endDate, limit);
        LocalDateTime start = parseDateTime(startDate);
        LocalDateTime end = parseDateTime(endDate);
        List<TopAttendeeDTO> result = userService.getTopAttendees(start, end, limit);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/preferences/category")
    public ResponseEntity<?> getUsersByCategoryAndBookings(
            @RequestParam String category,
            @RequestParam int minBookings
    ) {
        log.info("Entering getUsersByCategoryAndBookings with category={}, minBookings={}", category, minBookings);
        try {
            List<User> users = userService.getUsersByCategoryAndMinBookings(category, minBookings);
            return ResponseEntity.ok(users);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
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

    @GetMapping("/search")
    public ResponseEntity<List<User>> searchUsers(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String role
    ) {
        List<User> users = userService.searchUsers(name, email, role);
        return ResponseEntity.ok(users);
    }


    private LocalDateTime parseDateTime(String dateStr) {
        try {
            return OffsetDateTime.parse(dateStr).toLocalDateTime();
        } catch (Exception ignored) {
        }
        try {
            return LocalDateTime.parse(dateStr);
        } catch (Exception ignored) {
        }
        return LocalDate.parse(dateStr.substring(0, 10)).atStartOfDay();
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        return ResponseEntity.badRequest().body("Email or phone number already exists");
    }

    // POST request for S1-TC_S1_11: Create a favorite venue
    @PostMapping("/{id}/venues")
    public ResponseEntity<FavoriteVenue> createFavoriteVenue(
            @PathVariable Long id,
            @RequestBody FavoriteVenue venue) {

        FavoriteVenue createdVenue = userService.createFavoriteVenue(id, venue);
        return ResponseEntity.status(HttpStatus.CREATED).body(createdVenue);
    }

    // GET request for S1-TC_S1_12: Get all favorite venues for a user
    @GetMapping("/{id}/venues")
    public ResponseEntity<List<FavoriteVenue>> getFavoriteVenues(@PathVariable Long id) {

        List<FavoriteVenue> venues = userService.getFavoriteVenues(id);
        return ResponseEntity.ok(venues);
    }

    // DELETE request for S1-TC_S1_13: Delete a favorite venue
    @DeleteMapping("/{userId}/venues/{venueId}")
    public ResponseEntity<Void> deleteFavoriteVenue(
            @PathVariable Long userId,
            @PathVariable Long venueId) {

        userService.deleteFavoriteVenue(userId, venueId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/activity")
    public ResponseEntity<UserActivityFeedResponse> getUserActivityFeed(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            HttpServletRequest request
    ) {
        UserActivityFeedResponse response = userService.getUserActivityFeed(
                id,
                page,
                size,
                request.getHeader("Authorization")
        );

        return ResponseEntity.ok(response);
    }
        @PutMapping("/{id}/role")
        public ResponseEntity<User> updateUserRole (
                @PathVariable Long id,
                @RequestBody RoleUpdateRequest request){

            User updated = userService.updateUserRole(id, request.getRole());
            return ResponseEntity.ok(updated);
        }
    }
