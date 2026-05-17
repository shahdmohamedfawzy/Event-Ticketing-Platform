package com.team23.eventticketing.user.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.contracts.events.UserDeactivatedEvent;
import com.team23.eventticketing.contracts.feign.BookingServiceClient;
import com.team23.eventticketing.contracts.dto.BookingSummaryDTO;
import com.team23.eventticketing.user.config.CacheUtils;
import com.team23.eventticketing.user.dto.*;
import com.team23.eventticketing.user.messaging.UserEventPublisher;
import com.team23.eventticketing.user.model.FavoriteVenue;
import com.team23.eventticketing.user.model.User;
import com.team23.eventticketing.user.model.UserRole;
import com.team23.eventticketing.user.model.UserStatus;
import com.team23.eventticketing.user.observer.AuthEvent;
import com.team23.eventticketing.user.observer.EntityObserver;
import com.team23.eventticketing.user.observer.MongoEventLogger;
import com.team23.eventticketing.user.repository.AuthEventQueryRepository;
import com.team23.eventticketing.user.repository.FavoriteVenueRepository;
import com.team23.eventticketing.user.repository.UserRepository;
import com.team23.eventticketing.user.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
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
    private final CacheUtils cacheUtils;
    private final ObjectMapper objectMapper;
    private final RedisTemplate<String, Object> redisTemplate;
    private final List<EntityObserver> observers = new CopyOnWriteArrayList<>();
    private final JwtService jwtService;
    private final AuthEventQueryRepository authEventQueryRepository;
    private final BookingServiceClient bookingServiceClient;
    private final UserEventPublisher userEventPublisher;

    public UserService(
            UserRepository userRepository,
            FavoriteVenueRepository favoriteVenueRepository,
            PasswordEncoder passwordEncoder,
            RedisTemplate<String, Object> redisTemplate,
            MongoEventLogger mongoEventLogger,
            ObjectMapper objectMapper,
            JwtService jwtService,
            AuthEventQueryRepository authEventQueryRepository,
            CacheUtils cacheUtils,
            BookingServiceClient bookingServiceClient,
            UserEventPublisher userEventPublisher
    ) {
        this.userRepository = userRepository;
        this.favoriteVenueRepository = favoriteVenueRepository;
        this.passwordEncoder = passwordEncoder;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.jwtService = jwtService;
        this.authEventQueryRepository = authEventQueryRepository;
        this.cacheUtils = cacheUtils;
        this.bookingServiceClient = bookingServiceClient;
        this.userEventPublisher = userEventPublisher;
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
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        int activeCount;

        MDC.put("userId", id.toString());
        try {
            log.info("Feign call -> booking-service:getActiveBookingCount userId={}", id);
            activeCount = bookingServiceClient.getActiveBookingCount(id);
        } catch (feign.FeignException e) {
            log.warn("Feign call to booking-service failed for userId={}: {}", id, e.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Booking service temporarily unavailable"
            );
        } finally {
            MDC.remove("userId");
        }

        if (activeCount > 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cannot deactivate: User has active bookings"
            );
        }

        if (user.getStatus() == UserStatus.DEACTIVATED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User is already deactivated");
        }

        user.setStatus(UserStatus.DEACTIVATED);
        User saved = userRepository.save(user);

        userEventPublisher.publishUserDeactivated(new UserDeactivatedEvent(saved.getId()));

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

    public UserBookingSummaryDTO getUserBookingSummary(Long userId) {
        String cacheKey = "user-service::S1-F3::" + userId;

        Object cached = cacheUtils.get(cacheKey);
        if (cached != null) {
            try {
                return objectMapper.readValue(cached.toString(), UserBookingSummaryDTO.class);
            } catch (Exception e) {
                log.warn("Redis cached value for S1-F3 could not be parsed for userId={}: {}", userId, e.getMessage());
            }
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        MDC.put("userId", userId.toString());
        BookingSummaryDTO summary;
        try {
            log.info("Feign call -> booking-service:getUserBookingSummary userId={}", userId);
            summary = bookingServiceClient.getUserBookingSummary(userId);
            log.info("bookingServiceClient.getUserBookingSummary returned successfully");
        } catch (feign.FeignException.NotFound e) {
            log.warn("No bookings found for userId={}, returning empty summary", userId);
            summary = BookingSummaryDTO.empty();
        } catch (feign.FeignException e) {
            log.warn("Feign call to booking-service failed for userId={}: {}", userId, e.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Booking service temporarily unavailable"
            );
        } finally {
            MDC.remove("userId");
        }

        UserBookingSummaryDTO dto = UserBookingSummaryDTO.builder()
                .userId(user.getId())
                .name(user.getName())
                .totalBookings(safeInt(summary.getTotalBookings()))
                .completedBookings(safeInt(summary.getCompletedBookings()))
                .cancelledBookings(safeInt(summary.getCancelledBookings()))
                .totalSpent(
                        summary.getTotalSpent() == null
                                ? 0.0
                                : summary.getTotalSpent().doubleValue()
                )
                .averageBookingAmount(
                        summary.getAverageBookingAmount() == null
                                ? 0.0
                                : summary.getAverageBookingAmount().doubleValue()
                )
                .build();

        try {
            cacheUtils.put(cacheKey, objectMapper.writeValueAsString(dto), 600);
        } catch (Exception e) {
            log.warn("Redis write failed for S1-F3 userId={}: {}", userId, e.getMessage());
        }

        return dto;
    }

    public List<TopAttendeeDTO> getTopAttendees(LocalDateTime startDate, LocalDateTime endDate, int limit) {
        if (startDate == null || endDate == null || !startDate.isBefore(endDate)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "startDate must be before endDate"
            );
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

        List<User> users = userRepository.findAll();
        List<TopAttendeeDTO> result = new ArrayList<>();

        String start = startDate.toLocalDate().toString();
        String end = endDate.toLocalDate().toString();

        for (User user : users) {
            MDC.put("userId", user.getId().toString());
            try {
                log.info("Feign call -> booking-service:getUserBookingTotal userId={}", user.getId());
                BigDecimal total = bookingServiceClient.getUserBookingTotal(user.getId(), start, end);

                double totalSpent = total == null ? 0.0 : total.doubleValue();

                log.info("Feign call -> booking-service:getTotalBookingCount userId={} status=COMPLETED", user.getId());
                long bookingCount = bookingServiceClient.getTotalBookingCount(user.getId(), "COMPLETED");

                result.add(TopAttendeeDTO.builder()
                        .userId(user.getId())
                        .name(user.getName())
                        .totalSpent(totalSpent)
                        .bookingCount(bookingCount)
                        .build());

            } catch (feign.FeignException e) {
                log.warn(
                        "Feign call to booking-service failed while computing S1-F6 for userId={}: {}",
                        user.getId(),
                        e.getMessage()
                );
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Booking service temporarily unavailable"
                );
            } finally {
                MDC.remove("userId");
            }
        }

        result = result.stream()
                .sorted(Comparator.comparing(TopAttendeeDTO::getTotalSpent).reversed())
                .limit(limit)
                .collect(Collectors.toList());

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

    public List<User> getUsersByCategoryAndMinBookings(String category, int minBookings) {
        if (category == null || category.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category must not be blank");
        }

        if (minBookings < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "minBookings must be >= 0");
        }

        String normalizedCategory = category.trim();
        String cacheKey = "user-service::S1-F9::" + normalizedCategory + "::" + minBookings;

        Object cached = cacheUtils.get(cacheKey);
        if (cached != null) {
            try {
                return objectMapper.readValue(
                        cached.toString(),
                        objectMapper.getTypeFactory().constructCollectionType(List.class, User.class)
                );
            } catch (Exception e) {
                log.warn("Redis cached value for S1-F9 could not be parsed: {}", e.getMessage());
            }
        }

        List<User> categoryUsers = userRepository.findUsersByFavoriteCategory(normalizedCategory);

        if (minBookings == 0) {
            try {
                cacheUtils.put(cacheKey, objectMapper.writeValueAsString(categoryUsers), 600);
            } catch (Exception e) {
                log.warn("Redis write failed for S1-F9: {}", e.getMessage());
            }
            return categoryUsers;
        }

        List<User> result = new ArrayList<>();

        for (User user : categoryUsers) {
            MDC.put("userId", user.getId().toString());
            try {
                log.info(
                        "Feign call -> booking-service:getTotalBookingCount userId={} status=COMPLETED",
                        user.getId()
                );

                long completedBookings = bookingServiceClient.getTotalBookingCount(
                        user.getId(),
                        "COMPLETED"
                );

                if (completedBookings >= minBookings) {
                    result.add(user);
                }

            } catch (feign.FeignException e) {
                log.warn(
                        "Feign call to booking-service failed while computing S1-F9 for userId={}: {}",
                        user.getId(),
                        e.getMessage()
                );
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Booking service temporarily unavailable"
                );
            } finally {
                MDC.remove("userId");
            }
        }

        try {
            cacheUtils.put(cacheKey, objectMapper.writeValueAsString(result), 600);
        } catch (Exception e) {
            log.warn("Redis write failed for S1-F9: {}", e.getMessage());
        }

        return result;
    }

    public List<User> findUsersByFavoriteCategory(String category, int minBookings) {
        return getUsersByCategoryAndMinBookings(category, minBookings);
    }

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
            redisTemplate.opsForValue().set(
                    cacheKey,
                    objectMapper.writeValueAsString(response),
                    5,
                    TimeUnit.MINUTES
            );
        } catch (Exception e) {
            log.warn("Redis write failed for S1-F12 userId {}: {}", pathUserId, e.getMessage());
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

    private int safeInt(Long value) {
        if (value == null) {
            return 0;
        }
        return Math.toIntExact(value);
    }
}