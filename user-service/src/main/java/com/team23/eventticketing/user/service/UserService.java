package com.team23.eventticketing.user.service;

import com.team23.eventticketing.user.dto.FavoriteVenueDTO;
import com.team23.eventticketing.user.dto.TopAttendeeDTO;
import com.team23.eventticketing.user.dto.UserBookingSummaryDTO;
import com.team23.eventticketing.user.dto.UserProfileDTO;
import com.team23.eventticketing.contracts.dto.BookingSummaryDTO;
import com.team23.eventticketing.contracts.feign.BookingServiceClient;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.user.adapter.ObjectArrayDtoAdapter;
import com.team23.eventticketing.user.config.CacheUtils;
import com.team23.eventticketing.user.dto.*;
import com.team23.eventticketing.user.exception.BadRequestException;
import com.team23.eventticketing.user.exception.ServiceUnavailableException;
import com.team23.eventticketing.user.model.FavoriteVenue;
import com.team23.eventticketing.user.model.User;
import com.team23.eventticketing.user.model.UserRole;
import com.team23.eventticketing.user.model.UserStatus;
import com.team23.eventticketing.user.repository.FavoriteVenueRepository;
import com.team23.eventticketing.user.repository.UserRepository;
import feign.FeignException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import com.team23.eventticketing.user.observer.AuthEvent;
import com.team23.eventticketing.user.observer.EntityObserver;
import com.team23.eventticketing.user.observer.MongoEventLogger;
import com.team23.eventticketing.user.repository.AuthEventQueryRepository;
import com.team23.eventticketing.user.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final FavoriteVenueRepository favoriteVenueRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectArrayDtoAdapter objectArrayDtoAdapter;
    private final CacheUtils cacheUtils;
    private final ObjectMapper objectMapper;
    private final RedisTemplate<String, Object> redisTemplate;
    private final List<EntityObserver> observers = new CopyOnWriteArrayList<>();
    private final JwtService jwtService;
    private final AuthEventQueryRepository authEventQueryRepository;
    private final BookingServiceClient bookingServiceClient;

    public UserService(
            UserRepository userRepository,
            FavoriteVenueRepository favoriteVenueRepository,
            PasswordEncoder passwordEncoder,
            RedisTemplate<String, Object> redisTemplate,
            MongoEventLogger mongoEventLogger,
            ObjectMapper objectMapper,
            JwtService jwtService,
            AuthEventQueryRepository authEventQueryRepository,
            ObjectArrayDtoAdapter objectArrayDtoAdapter,
            BookingServiceClient bookingServiceClient,
            CacheUtils cacheUtils

    ) {
        this.userRepository = userRepository;
        this.favoriteVenueRepository = favoriteVenueRepository;
        this.passwordEncoder = passwordEncoder;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.jwtService = jwtService;
        this.authEventQueryRepository = authEventQueryRepository;
        this.objectArrayDtoAdapter = objectArrayDtoAdapter;
        this.bookingServiceClient = bookingServiceClient;
        this.cacheUtils = cacheUtils;
        this.observers.add(mongoEventLogger);

    }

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

        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", userId);
        payload.put("venueId", venueId);
        notifyObservers("DEFAULT_VENUE_SET", payload);

        cacheUtils.evict("user-service::user::" + userId);
        cacheUtils.evictByPattern("user-service::S1-F8::*");
        cacheUtils.evictByPattern("user-service::S1-F12::*");

        return savedUser;
    }

    // S1-F5 Filter Users by Preference
    @Cacheable(value = "user-service::S1-F5", key = "T(java.util.Objects).hash(#key, #value)")
    public List<User> searchUsersByPreference(String key, String value) {
        if (key == null || key.trim().isEmpty() || value == null || value.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Preference key and value must not be blank");
        }
        return userRepository.findUsersByPreference(key, value);
    }

    @Transactional
    public User createUser(User user) {
        encodePasswordIfPresent(user);
        User saved = userRepository.save(user);
        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", saved.getId());
        payload.put("name", saved.getName());
        payload.put("email", saved.getEmail());
        notifyObservers("USER_CREATED", payload);

        return saved;
    }

    @Cacheable(value = "user-service::user", key = "#id")
    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    @CacheEvict(value = "user-service::user", key = "#id")
    @Transactional
    public User updateUser(Long id, User user) {
        User existing = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        if (user.getName() != null) existing.setName(user.getName());
        if (user.getEmail() != null) existing.setEmail(user.getEmail());
        if (user.getPassword() != null) existing.setPassword(passwordEncoder.encode(user.getPassword()));
        if (user.getPhone() != null) existing.setPhone(user.getPhone());
        if (user.getRole() != null) existing.setRole(user.getRole());
        if (user.getStatus() != null) existing.setStatus(user.getStatus());
        if (user.getPreferences() != null) existing.setPreferences(user.getPreferences());

        User saved = userRepository.save(existing);

        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", id);
        payload.put("updatedFields", user);
        notifyObservers("USER_UPDATED", payload);

        invalidateUserCaches(id);

        return saved;
    }

    @CacheEvict(value = "user-service::user", key = "#id")
    @Transactional
    public void deleteUser(Long id) {
        if (!userRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }
        userRepository.deleteById(id);

        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", id);
        notifyObservers("USER_DELETED", payload);

        invalidateUserCaches(id);
    }

    @CacheEvict(value = "user-service::user", key = "#id")
    @Transactional
    public User deactivateUser(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        MDC.put("userId", id.toString());
        int activeCount = 0;
        try {
            log.info("Calling bookingServiceClient.getActiveBookingCount with userId={}", id);
            activeCount = bookingServiceClient.getActiveBookingCount(id);
            log.info("bookingServiceClient.getActiveBookingCount returned successfully");
        } catch (FeignException.NotFound e) {
            activeCount = 0;
        } catch (FeignException e) {
            log.warn("Feign call to booking-service failed for userId={}: {}", id, e.getMessage());
            throw new ServiceUnavailableException("Booking service temporarily unavailable");
        } finally {
            MDC.remove("userId");
        }

        if (activeCount > 0) {
            throw new BadRequestException("User has active bookings");
        }
        if (user.getStatus() == UserStatus.DEACTIVATED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User is already deactivated");
        }
        user.setStatus(UserStatus.DEACTIVATED);
        User saved = userRepository.save(user);

        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", id);
        payload.put("status", "DEACTIVATED");
        notifyObservers("USER_DEACTIVATED", payload);

        invalidateUserCaches(id);

        return saved;
    }

    @CacheEvict(value = "user-service::user", key = "#id")
    @Transactional
    public User updateUserPreferences(Long id, Map<String, Object> newPreferences) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        if (newPreferences != null) {
            Map<String, Object> currentPreferences = user.getPreferences();
            if (currentPreferences == null) {
                currentPreferences = new HashMap<>();
            }
            currentPreferences.putAll(newPreferences);
            user.setPreferences(currentPreferences);
        }

        User saved = userRepository.save(user);

        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", id);
        payload.put("updatedFields", newPreferences);
        notifyObservers("USER_UPDATED", payload);

        invalidateUserCaches(id);

        return saved;
    }

    // S1-F3 Booking Summary
    public UserBookingSummaryDTO getUserBookingSummary(Long userId) {
        String cacheKey = "user-service::S1-F3::" + userId;

        Object cached = cacheUtils.get(cacheKey);
        if (cached != null) {
            try {
                return objectMapper.readValue(cached.toString(), UserBookingSummaryDTO.class);
            } catch (Exception ignored) {
            }
        }

        if (!userRepository.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        MDC.put("userId", userId.toString());
        BookingSummaryDTO summary;
        try {
            log.info("Calling bookingServiceClient.getUserBookingSummary with userId={}", userId);
            summary = bookingServiceClient.getUserBookingSummary(userId);
            log.info("bookingServiceClient.getUserBookingSummary returned successfully");
        } catch (FeignException.NotFound e) {
            log.warn("No bookings found for userId={}, returning empty summary", userId);
            summary = BookingSummaryDTO.empty();
        } catch (FeignException e) {
            log.warn("Feign call to booking-service failed for userId={}: {}", userId, e.getMessage());
            throw new ServiceUnavailableException("Booking service temporarily unavailable");
        } finally {
            MDC.remove("userId");
        }

        UserBookingSummaryDTO dto = new UserBookingSummaryDTO();
        dto.setUserId(userId);
        dto.setName(user.getName());
        dto.setTotalBookings(summary.getTotalBookings().intValue());
        dto.setCompletedBookings(summary.getCompletedBookings().intValue());
        dto.setCancelledBookings(summary.getCancelledBookings().intValue());
        dto.setTotalSpent(summary.getTotalSpent().doubleValue());
        dto.setAverageBookingAmount(summary.getAverageBookingAmount().doubleValue());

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

    // S1-F6 Top Attendees
    public List<TopAttendeeDTO> getTopAttendees(LocalDateTime startDate, LocalDateTime endDate, int limit) {
        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate must not be after endDate");
        }

        String cacheKey = "user-service::S1-F6::" + startDate + "::" + endDate + "::" + limit;

        try {
            Object cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                return objectMapper.readValue(
                        cached.toString(),
                        new TypeReference<List<TopAttendeeDTO>>() {}
                );
            }
        } catch (Exception e) {
            log.warn("Redis read failed for S1-F6: {}", e.getMessage());
        }

        List<User> allUsers = userRepository.findAll();
        List<TopAttendeeDTO> result = new ArrayList<>();

        for (User user : allUsers) {
            MDC.put("userId", user.getId().toString());
            BigDecimal total = BigDecimal.ZERO;
            try {
                log.info("Calling bookingServiceClient.getUserBookingTotal with userId={}", user.getId());
                total = bookingServiceClient.getUserBookingTotal(
                        user.getId(), startDate.toString(), endDate.toString());
                log.info("bookingServiceClient.getUserBookingTotal returned successfully");
            } catch (FeignException.NotFound e) {
                total = BigDecimal.ZERO;
            } catch (FeignException e) {
                log.warn("Feign call to booking-service failed for userId={}: {}",
                        user.getId(), e.getMessage());
                total = BigDecimal.ZERO;
            } finally {
                MDC.remove("userId");
            }
            result.add(TopAttendeeDTO.builder()
                    .userId(user.getId())
                    .name(user.getName())
                    .totalSpent(total.doubleValue())
                    .build());
        }

        result.sort((a, b) -> b.getTotalSpent().compareTo(a.getTotalSpent()));
        result = result.stream().limit(limit).collect(Collectors.toList());

        try {
            redisTemplate.opsForValue().set(
                    cacheKey,
                    objectMapper.writeValueAsString(result),
                    10,
                    TimeUnit.MINUTES
            );
        } catch (Exception e) {
            log.warn("Redis write failed for S1-F6: {}", e.getMessage());
        }

        return result;
    }

    // S1-F9
    public List<User> getUsersByCategoryAndMinBookings(String category, int minBookings) {
        if (category == null || category.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category must not be blank");
        }
        List<User> categoryMatchingUsers = userRepository.findUsersByPreference("favoriteCategory", category);
        List<User> filtered = new ArrayList<>();
        for (User user : categoryMatchingUsers) {
            MDC.put("userId", user.getId().toString());
            long count = 0L;
            try {
                log.info("Calling bookingServiceClient.getTotalBookingCount with userId={}", user.getId());
                count = bookingServiceClient.getTotalBookingCount(user.getId(), null);
                log.info("bookingServiceClient.getTotalBookingCount returned successfully");
            } catch (FeignException.NotFound e) {
                count = 0L;
            } catch (FeignException e) {
                log.warn("Feign call to booking-service failed for userId={}: {}",
                        user.getId(), e.getMessage());
                count = 0L;
            } finally {
                MDC.remove("userId");
            }
            if (count >= minBookings) {
                filtered.add(user);
            }
        }
        return filtered;
    }

    public List<User> findUsersByFavoriteCategory(String category, int minBookings) {
        return getUsersByCategoryAndMinBookings(category, minBookings);
    }

    // Add Favorite Venue
//    public FavoriteVenueDTO addFavoriteVenue(Long userId, FavoriteVenueDTO dto) {
//        User user = userRepository.findById(userId)
//                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
//
//        FavoriteVenue venue = new FavoriteVenue();
//        venue.setLabel(dto.getLabel());
//        venue.setVenueName(dto.getVenueName());
//        venue.setLocation(dto.getLocation());
//        venue.setCapacity(dto.getCapacity());
//        venue.setIsDefault(dto.getIsDefault());
//        venue.setMetadata(dto.getMetadata());
//        venue.setUser(user);
//
//        FavoriteVenue savedVenue = favoriteVenueRepository.save(venue);
//
//        return new FavoriteVenueDTO(
//                savedVenue.getLabel(),
//                savedVenue.getVenueName(),
//                savedVenue.getLocation(),
//                savedVenue.getCapacity(),
//                savedVenue.getIsDefault(),
//                savedVenue.getMetadata()
//        );
//    }

    // S1-F8 User Profile
//    public UserProfileDTO getUserProfile(Long userId) {
//        User user = userRepository.findWithFavoriteVenuesById(userId)
//                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
//
//        List<FavoriteVenueDTO> venueDTOs = user.getFavoriteVenues()
//                .stream()
//                .map(v -> new FavoriteVenueDTO(
//                        v.getLabel(),
//                        v.getVenueName(),
//                        v.getLocation(),
//                        v.getCapacity(),
//                        v.getIsDefault(),
//                        v.getMetadata()
//                ))
//                .collect(Collectors.toList());
//
//        return new UserProfileDTO(
//                user.getId(),
//                user.getName(),
//                user.getEmail(),
//                user.getPhone(),
//                user.getPreferences(),
//                venueDTOs
//        );
//    }

//    // S1-F1 Search Users
//    @Cacheable(value = "user-service::S1-F1", key = "T(java.util.Objects).hash(#name, #email, #role)")
//
//        String cacheKey = "user-service::S1-F9::" + category + "_" + minBookings;
//
//        Object cached = cacheUtils.get(cacheKey);
//        if (cached != null) {
//            try {
//                return objectMapper.readValue(
//                        cached.toString(),
//                        objectMapper.getTypeFactory().constructCollectionType(List.class, User.class)
//                );
//            } catch (Exception ignored) {
//            }
//        }
//
//        List<User> result = userRepository.findUsersByCategoryAndMinBookings(category, minBookings);
//
//        try {
//            cacheUtils.put(cacheKey, objectMapper.writeValueAsString(result), 600);
//        } catch (Exception ignored) {
//        }
//
//        return result;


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
        String cacheKey = "user-service::S1-F8::" + userId;

        try {
            Object cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                return objectMapper.readValue(cached.toString(), UserProfileDTO.class);
            }
        } catch (Exception e) {
            log.warn("Redis read failed for S1-F8: {}", e.getMessage());
        }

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

        UserProfileDTO dto = UserProfileDTO.builder()
                .userId(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .preferences(user.getPreferences())
                .favoriteVenues(venueDTOs)
                .build();

        try {
            redisTemplate.opsForValue().set(
                    cacheKey,
                    objectMapper.writeValueAsString(dto),
                    15,
                    TimeUnit.MINUTES
            );
        } catch (Exception e) {
            log.warn("Redis write failed for S1-F8: {}", e.getMessage());
        }

        return dto;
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

        FavoriteVenue saved = favoriteVenueRepository.save(venue);

        Map<String, Object> payload = new HashMap<>();
        payload.put("venueId", saved.getId());
        payload.put("userId", userId);
        payload.put("venueName", saved.getVenueName());
        notifyObservers("VENUE_CREATED", payload);

        invalidateUserCaches(userId);

        return saved;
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

        Map<String, Object> payload = new HashMap<>();
        payload.put("venueId", venueId);
        payload.put("userId", userId);
        notifyObservers("VENUE_DELETED", payload);

        invalidateUserCaches(userId);
    }

    public UserActivityFeedResponse getUserActivityFeed(
            Long pathUserId,
            int page,
            int size,
            String authorizationHeader
    ) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be >= 0");
        }

        if (size < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "size must be >= 0");
        }

        if (size == 0) {
            size = 10;
        }

        if (size > 100) {
            size = 100;
        }

        Long tokenUserId = extractUserIdFromBearerToken(authorizationHeader);

        if (!isAdmin() && !tokenUserId.equals(pathUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only view your own activity feed");
        }

        if (!userRepository.existsById(pathUserId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }

        String cacheKey = "user-service::S1-F12::" + pathUserId + "::" + page + "::" + size;

        try {
            Object cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                return objectMapper.readValue(
                        cached.toString(),
                        new TypeReference<UserActivityFeedResponse>() {}
                );
            }
        } catch (Exception e) {
            log.warn("Redis read failed for S1-F12 userId {}: {}", pathUserId, e.getMessage());
        }

        List<AuthEvent> events = authEventQueryRepository.findByUserId(pathUserId, page, size);
        long totalElements = authEventQueryRepository.countByUserId(pathUserId);
        int totalPages = (int) Math.ceil((double) totalElements / size);

        List<UserActivityDTO> activities = events.stream()
                .map(event -> {
                    Map<String, Object> cleanedDetails = new HashMap<>();

                    if (event.getDetails() != null) {
                        cleanedDetails.putAll(event.getDetails());
                        cleanedDetails.remove("action");
                    }

                    return UserActivityDTO.builder()
                            .action(event.getAction())
                            .timestamp(event.getTimestamp() != null ? event.getTimestamp().toString() : null)
                            .details(cleanedDetails)
                            .build();
                })
                .collect(Collectors.toList());

        UserActivityFeedResponse response = UserActivityFeedResponse.builder()
                .userId(pathUserId)
                .page(page)
                .size(size)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .activities(activities)
                .build();

        try {
            String json = objectMapper.writeValueAsString(response);
            log.info("S1-F12 JSON to cache: {}", json);
            redisTemplate.opsForValue().set(
                    cacheKey,
                    json,
                    5,
                    TimeUnit.MINUTES
            );
            log.info("S1-F12 cached successfully with key: {}", cacheKey);
        } catch (Exception e) {
            log.warn("Redis write failed for S1-F12 userId {}: {}", pathUserId, e.getMessage());
            log.error("Full serialization/redis error: ", e);
        }

        return response;
    }

    @Transactional
    public User updateUserRole(Long id, String requestedRole) {
        if (requestedRole == null || requestedRole.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role is required");
        }

        UserRole newRole;

        try {
            newRole = UserRole.valueOf(requestedRole.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid role: " + requestedRole);
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        UserRole oldRole = user.getRole();

        if (oldRole == newRole) {
            return user;
        }

        user.setRole(newRole);
        User saved = userRepository.save(user);

        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", id);
        payload.put("oldRole", oldRole.name());
        payload.put("newRole", newRole.name());

        notifyObservers("ROLE_CHANGED", payload);

        invalidateUserCaches(id);

        return saved;
    }

    private void encodePasswordIfPresent(User user) {
        if (user.getPassword() != null && !user.getPassword().startsWith("$2")) {
            user.setPassword(passwordEncoder.encode(user.getPassword()));
        }
    }

    private void invalidateUserCaches(Long userId) {
        try {
            redisTemplate.delete("user-service::user::" + userId);

            String[] patterns = {
                    "user-service::S1-F1::*",
                    "user-service::S1-F3::" + userId,
                    "user-service::S1-F5::*",
                    "user-service::S1-F6::*",
                    "user-service::S1-F8::" + userId,
                    "user-service::S1-F9::*",
                    "user-service::S1-F12::" + userId + "::*"
            };

            for (String pattern : patterns) {
                if (pattern.contains("*")) {
                    Set<String> keys = redisTemplate.keys(pattern);
                    if (keys != null && !keys.isEmpty()) {
                        redisTemplate.delete(keys);
                    }
                } else {
                    redisTemplate.delete(pattern);
                }
            }
        } catch (Exception e) {
            log.warn("Cache invalidation failed for userId {}: {}", userId, e.getMessage());
        }
    }

    private Long extractUserIdFromBearerToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing or malformed Authorization header");
        }

        String token = authorizationHeader.substring(7);
        return jwtService.extractUserId(token);
    }

    private boolean isAdmin() {
        return org.springframework.security.core.context.SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getAuthorities()
                .stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    public User getUserByIdWithOwnerCheck(Long id, String authHeader) {
        Long tokenUserId = extractUserIdFromBearerToken(authHeader);
        if (!isAdmin() && !tokenUserId.equals(id)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    @Transactional
    public User updateUserWithOwnerCheck(Long id, User user, String authHeader) {
        Long tokenUserId = extractUserIdFromBearerToken(authHeader);
        if (!isAdmin() && !tokenUserId.equals(id)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        return updateUser(id, user);
    }

    @Transactional
    public void deleteUserWithOwnerCheck(Long id, String authHeader) {
        Long tokenUserId = extractUserIdFromBearerToken(authHeader);
        if (!isAdmin() && !tokenUserId.equals(id)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        deleteUser(id);
    }
}
