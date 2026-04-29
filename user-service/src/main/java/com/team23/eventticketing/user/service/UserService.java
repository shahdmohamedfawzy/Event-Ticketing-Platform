package com.team23.eventticketing.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.user.adapter.ObjectArrayDtoAdapter;
import com.team23.eventticketing.user.config.CacheUtils;
import com.team23.eventticketing.user.dto.FavoriteVenueDTO;
import com.team23.eventticketing.user.dto.TopAttendeeDTO;
import com.team23.eventticketing.user.dto.UserBookingSummaryDTO;
import com.team23.eventticketing.user.dto.UserProfileDTO;
import com.team23.eventticketing.user.model.FavoriteVenue;
import com.team23.eventticketing.user.model.User;
import com.team23.eventticketing.user.model.UserStatus;
import com.team23.eventticketing.user.observer.EntityObserver;
import com.team23.eventticketing.user.observer.MongoEventLogger;
import com.team23.eventticketing.user.repository.FavoriteVenueRepository;
import com.team23.eventticketing.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final FavoriteVenueRepository favoriteVenueRepository;
    private final ObjectArrayDtoAdapter objectArrayDtoAdapter;
    private final CacheUtils cacheUtils;
    private final ObjectMapper objectMapper;


    private final List<EntityObserver> observers = new CopyOnWriteArrayList<>();

    public UserService(UserRepository userRepository,
                       FavoriteVenueRepository favoriteVenueRepository,
                       ObjectArrayDtoAdapter objectArrayDtoAdapter,
                       CacheUtils cacheUtils,
                       ObjectMapper objectMapper,
                       MongoEventLogger mongoEventLogger) {
        this.userRepository = userRepository;
        this.favoriteVenueRepository = favoriteVenueRepository;
        this.objectArrayDtoAdapter = objectArrayDtoAdapter;
        this.cacheUtils = cacheUtils;
        this.objectMapper = objectMapper;
        // register MongoEventLogger at construction
        this.observers.add(mongoEventLogger);
    }

    // GoF Observer subject methods

    public void register(EntityObserver observer) {
        observers.add(observer);
    }

    public void unregister(EntityObserver observer) {
        observers.remove(observer);
    }

    public void notifyObservers(String eventType, Object payload) {
        for (EntityObserver observer : observers) {
            observer.onEvent(eventType, payload);
        }
    }

    // S1-F7 Set Default Favorite Venue (modified: Observer + cache)

    @Transactional
    public User setDefaultFavoriteVenue(Long userId, Long venueId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        FavoriteVenue targetVenue = favoriteVenueRepository.findById(venueId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venue not found"));

        if (targetVenue.getUser() == null || !targetVenue.getUser().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Venue does not belong to this user");
        }

        if (user.getFavoriteVenues() != null) {
            user.getFavoriteVenues().forEach(venue -> venue.setIsDefault(false));
        }

        targetVenue.setIsDefault(true);
        favoriteVenueRepository.save(targetVenue);
        User savedUser = userRepository.save(user);

        // Observer — after successful PG save
        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", userId);
        payload.put("venueId", venueId);
        notifyObservers("DEFAULT_VENUE_SET", payload);

        // Cache invalidation
        cacheUtils.evict("user-service::user::" + userId);
        cacheUtils.evictByPattern("user-service::S1-F8::*");
        cacheUtils.evictByPattern("user-service::S1-F12::*");

        return savedUser;
    }

    //  S1-F5 Filter Users by Preference

    public List<User> searchUsersByPreference(String key, String value) {
        if (key == null || key.trim().isEmpty() || value == null || value.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Preference key and value must not be blank");
        }
        return userRepository.findUsersByPreference(key, value);
    }

    // CRUD User (unchanged)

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

        if (user.getName() != null) existing.setName(user.getName());
        if (user.getEmail() != null) existing.setEmail(user.getEmail());
        if (user.getPassword() != null) existing.setPassword(user.getPassword());
        if (user.getPhone() != null) existing.setPhone(user.getPhone());
        if (user.getRole() != null) existing.setRole(user.getRole());
        if (user.getStatus() != null) existing.setStatus(user.getStatus());
        if (user.getPreferences() != null) existing.setPreferences(user.getPreferences());

        return userRepository.save(existing);
    }

    @Transactional
    public void deleteUser(Long id) {
        if (!userRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }
        userRepository.deleteById(id);
    }

    @Transactional
    public User deactivateUser(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        long activeCount = userRepository.countActiveBookingsByUserId(id);
        if (activeCount > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot deactivate: User has pending or confirmed bookings");
        }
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

    // S1-F3 Get User Booking Summary (modified: cache + adapter)

    public UserBookingSummaryDTO getUserBookingSummary(Long userId) {
        String cacheKey = "user-service::S1-F3::" + userId;

        // cache-aside: check Redis first
        Object cached = cacheUtils.get(cacheKey);
        if (cached != null) {
            try {
                return objectMapper.readValue(cached.toString(), UserBookingSummaryDTO.class);
            } catch (Exception ignored) {
                // deserialization failed — fall through to DB
            }
        }

        if (!userRepository.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }

        List<Object[]> results = userRepository.getUserBookingSummaryNative(userId);

        if (results.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User summary data could not be generated");
        }

        // Adapter converts Object[] → DTO via Builder
        UserBookingSummaryDTO dto = objectArrayDtoAdapter.adapt(results.get(0));

        // store in Redis — 10 min TTL (600 seconds)
        try {
            String json = objectMapper.writeValueAsString(dto);
            System.out.println("Cache JSON: " + json);
            cacheUtils.put(cacheKey, json, 600);
            System.out.println("Cache put attempted for key: " + cacheKey);
            Object verify = cacheUtils.get(cacheKey);
            System.out.println("Cache verify result: " + verify);
        } catch (Exception e) {
            System.out.println("Cache put FAILED: " + e.getMessage());
            e.printStackTrace();
        }

        return dto;
    }

    // S1-F6 Top Attendees (unchanged)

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

    // S1-F9 Find Users by Category + Min Bookings (modified: cache)

    public List<User> getUsersByCategoryAndMinBookings(String category, int minBookings) {
        if (category == null || category.trim().isEmpty()) {
            throw new IllegalArgumentException("Category must not be blank");
        }

        String cacheKey = "user-service::S1-F9::" + category + "_" + minBookings;

        Object cached = cacheUtils.get(cacheKey);
        if (cached != null) {
            try {
                return objectMapper.readValue(
                        cached.toString(),
                        objectMapper.getTypeFactory().constructCollectionType(List.class, User.class)
                );
            } catch (Exception ignored) {
                // fall through to DB
            }
        }

        List<User> result = userRepository.findUsersByCategoryAndMinBookings(category, minBookings);

        try {
            cacheUtils.put(cacheKey, objectMapper.writeValueAsString(result), 600);
        } catch (Exception ignored) {
            // soft dependency
        }

        return result;
    }

    // Favorite Venue helpers

    public FavoriteVenueDTO addFavoriteVenue(Long userId, FavoriteVenueDTO dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        FavoriteVenue venue = new FavoriteVenue();
        venue.setLabel(dto.getLabel());
        venue.setVenueName(dto.getVenueName());
        venue.setLocation(dto.getLocation());
        venue.setCapacity(dto.getCapacity());
        venue.setIsDefault(dto.getIsDefault());
        venue.setMetadata(dto.getMetadata());
        venue.setUser(user);

        FavoriteVenue savedVenue = favoriteVenueRepository.save(venue);

        return new FavoriteVenueDTO(
                savedVenue.getLabel(),
                savedVenue.getVenueName(),
                savedVenue.getLocation(),
                savedVenue.getCapacity(),
                savedVenue.getIsDefault(),
                savedVenue.getMetadata()
        );
    }

    public UserProfileDTO getUserProfile(Long userId) {
        User user = userRepository.findWithFavoriteVenuesById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        List<FavoriteVenueDTO> venueDTOs = user.getFavoriteVenues()
                .stream()
                .map(v -> new FavoriteVenueDTO(
                        v.getLabel(),
                        v.getVenueName(),
                        v.getLocation(),
                        v.getCapacity(),
                        v.getIsDefault(),
                        v.getMetadata()
                ))
                .collect(Collectors.toList());

        return new UserProfileDTO(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getPreferences(),
                venueDTOs
        );
    }

    public List<User> searchUsers(String name, String email, String role) {
        return userRepository.searchUsers(name, email, role);
    }

    @Transactional
    public FavoriteVenue createFavoriteVenue(Long userId, FavoriteVenue venue) {
        User user = getUserById(userId);
        venue.setUser(user);
        if (venue.getIsDefault() == null) {
            venue.setIsDefault(false);
        }
        return favoriteVenueRepository.save(venue);
    }

    @Transactional(readOnly = true)
    public List<FavoriteVenue> getFavoriteVenues(Long userId) {
        getUserById(userId);
        return favoriteVenueRepository.findByUserId(userId);
    }

    @Transactional
    public void deleteFavoriteVenue(Long userId, Long venueId) {
        if (!favoriteVenueRepository.existsById(venueId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Venue not found");
        }
        favoriteVenueRepository.deleteById(venueId);
    }
}