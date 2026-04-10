package com.team23.eventticketing.user.service;

import com.team23.eventticketing.user.dto.TopAttendeeDTO;
import com.team23.eventticketing.user.model.User;
import com.team23.eventticketing.user.model.UserStatus;
import com.team23.eventticketing.user.dto.UserBookingSummaryDTO;
import com.team23.eventticketing.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.team23.eventticketing.user.model.FavoriteVenue;
import com.team23.eventticketing.user.repository.FavoriteVenueRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final FavoriteVenueRepository favoriteVenueRepository;

    public UserService(UserRepository userRepository, FavoriteVenueRepository favoriteVenueRepository) {
        this.userRepository = userRepository;
        this.favoriteVenueRepository = favoriteVenueRepository;
    }

    @Transactional
    public User setDefaultFavoriteVenue(Long userId, Long venueId) {

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        FavoriteVenue targetVenue = favoriteVenueRepository.findById(venueId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venue not found"));

        if (targetVenue.getUser() == null || !targetVenue.getUser().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Venue does not belong to this user");
        }

        for (FavoriteVenue venue : user.getFavoriteVenues()) {
            venue.setIsDefault(false);
        }

        targetVenue.setIsDefault(true);

        return userRepository.save(user);
    }

    public List<User> searchUsersByPreference(String key, String value) {

        if (key == null || key.trim().isEmpty() || value == null || value.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Preference key and value must not be blank");
        }

        return userRepository.findUsersByPreference(key, value);
    }

    @Transactional
    public User createUser(User user) {
        return userRepository.save(user);
    }

    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    @Transactional
    public User updateUser(Long id, User user) {
        User existing = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        if (user.getName() != null) {
            existing.setName(user.getName());
        }
        if (user.getEmail() != null) {
            existing.setEmail(user.getEmail());
        }
        if (user.getPassword() != null) {
            existing.setPassword(user.getPassword());
        }
        if (user.getPhone() != null) {
            existing.setPhone(user.getPhone());
        }
        if (user.getRole() != null) {
            existing.setRole(user.getRole());
        }
        if (user.getStatus() != null) {
            existing.setStatus(user.getStatus());
        }
        if (user.getPreferences() != null) {
            existing.setPreferences(user.getPreferences());
        }

        return userRepository.save(existing);
    }

    @Transactional
    public void deleteUser(Long id) {
        userRepository.deleteById(id);
    }

    @Transactional
    public User deactivateUser(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        user.setStatus(UserStatus.DEACTIVATED);
        return userRepository.save(user);
    }

    @Transactional
    public User updateUserPreferences(Long id, Map<String, Object> newPreferences) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        if (newPreferences != null) {
            Map<String, Object> currentPreferences = user.getPreferences();
            if (currentPreferences == null) {
                currentPreferences = new java.util.HashMap<>();
            }
            currentPreferences.putAll(newPreferences);
            user.setPreferences(currentPreferences);
        }

        return userRepository.save(user);
    }


    public UserBookingSummaryDTO getUserBookingSummary(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }

        List<Object[]> results = userRepository.getUserBookingSummaryNative(userId);

        if (results.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User summary data could not be generated");
        }

        Object[] row = results.get(0);

        UserBookingSummaryDTO dto = new UserBookingSummaryDTO();

        dto.setUserId(((Number) row[0]).longValue());
        dto.setName((String) row[1]);
        dto.setTotalBookings(((Number) row[2]).intValue());
        dto.setCompletedBookings(((Number) row[3]).intValue());
        dto.setCancelledBookings(((Number) row[4]).intValue());
        dto.setTotalSpent(((Number) row[5]).doubleValue());
        dto.setAverageBookingAmount(((Number) row[6]).doubleValue());

        return dto;
    }


    public List<TopAttendeeDTO> getTopAttendees(LocalDateTime startDate, LocalDateTime endDate, int limit) {
        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate must not be after endDate");
        }
        List<Object[]> rows = userRepository.findTopAttendeesBySpending(startDate, endDate, limit);
        List<TopAttendeeDTO> result = new ArrayList<>();
        for (Object[] row : rows) {
            result.add(new TopAttendeeDTO(
                    ((Number) row[0]).longValue(),
                    (String) row[1],
                    ((Number) row[2]).doubleValue(),
                    ((Number) row[3]).longValue()
            ));
        }
        return result;
    }
    public List<User> getUsersByCategoryAndMinBookings(String category, int minBookings) {

        // ✅ Validation
        if (category == null || category.trim().isEmpty()) {
            throw new IllegalArgumentException("Category must not be blank");
        }

        return userRepository.findUsersByCategoryAndMinBookings(category, minBookings);
    }
}

