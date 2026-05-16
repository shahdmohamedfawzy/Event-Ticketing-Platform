package com.team23.eventticketing.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.contracts.dto.BookingSummaryDTO;
import com.team23.eventticketing.contracts.feign.BookingServiceClient;
import com.team23.eventticketing.user.adapter.ObjectArrayDtoAdapter;
import com.team23.eventticketing.user.config.CacheUtils;
import com.team23.eventticketing.user.dto.TopAttendeeDTO;
import com.team23.eventticketing.user.dto.UserBookingSummaryDTO;
import com.team23.eventticketing.user.exception.ServiceUnavailableException;
import com.team23.eventticketing.user.model.User;
import com.team23.eventticketing.user.model.UserRole;
import com.team23.eventticketing.user.model.UserStatus;
import com.team23.eventticketing.user.observer.MongoEventLogger;
import com.team23.eventticketing.user.repository.AuthEventQueryRepository;
import com.team23.eventticketing.user.repository.FavoriteVenueRepository;
import com.team23.eventticketing.user.repository.UserRepository;
import com.team23.eventticketing.user.security.JwtService;
import feign.FeignException;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class UserServiceFeignErrorHandlingTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private FavoriteVenueRepository favoriteVenueRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private MongoEventLogger mongoEventLogger;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private JwtService jwtService;
    @Mock
    private AuthEventQueryRepository authEventQueryRepository;
    @Mock
    private ObjectArrayDtoAdapter objectArrayDtoAdapter;
    @Mock
    private BookingServiceClient bookingServiceClient;
    @Mock
    private CacheUtils cacheUtils;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(
                userRepository,
                favoriteVenueRepository,
                passwordEncoder,
                redisTemplate,
                mongoEventLogger,
                objectMapper,
                jwtService,
                authEventQueryRepository,
                objectArrayDtoAdapter,
                bookingServiceClient,
                cacheUtils
        );
    }

    @Test
    void getUserBookingSummary_whenBookingServiceReturnsSummary_returnsExpectedSummary(CapturedOutput output) {
        Long userId = 1L;
        User user = user(userId, "Sarah");
        BookingSummaryDTO summary = bookingSummary(3L, 2L, 1L, "150.50", "50.17");

        when(cacheUtils.get("user-service::S1-F3::" + userId)).thenReturn(null);
        when(userRepository.existsById(userId)).thenReturn(true);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(bookingServiceClient.getUserBookingSummary(userId)).thenReturn(summary);

        UserBookingSummaryDTO result = userService.getUserBookingSummary(userId);

        assertThat(result.getUserId()).isEqualTo(userId);
        assertThat(result.getName()).isEqualTo("Sarah");
        assertThat(result.getTotalBookings()).isEqualTo(3);
        assertThat(result.getCompletedBookings()).isEqualTo(2);
        assertThat(result.getCancelledBookings()).isEqualTo(1);
        assertThat(result.getTotalSpent()).isEqualTo(150.50);
        assertThat(result.getAverageBookingAmount()).isEqualTo(50.17);
        assertThat(output).contains("Calling bookingServiceClient.getUserBookingSummary");
        assertThat(output).contains("bookingServiceClient.getUserBookingSummary returned successfully");
    }

    @Test
    void getUserBookingSummary_whenLocalUserDoesNotExist_throws404AndDoesNotCallBookingService() {
        Long userId = 404L;

        when(cacheUtils.get("user-service::S1-F3::" + userId)).thenReturn(null);
        when(userRepository.existsById(userId)).thenReturn(false);

        assertThatThrownBy(() -> userService.getUserBookingSummary(userId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting("statusCode")
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(bookingServiceClient, never()).getUserBookingSummary(userId);
    }

    @Test
    void getUserBookingSummary_whenBookingServiceReturnsNotFound_returnsEmptySummary(CapturedOutput output) {
        Long userId = 2L;
        User user = user(userId, "Mona");

        when(cacheUtils.get("user-service::S1-F3::" + userId)).thenReturn(null);
        when(userRepository.existsById(userId)).thenReturn(true);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(bookingServiceClient.getUserBookingSummary(userId)).thenThrow(feignNotFound());

        UserBookingSummaryDTO result = userService.getUserBookingSummary(userId);

        assertThat(result.getTotalBookings()).isZero();
        assertThat(result.getCompletedBookings()).isZero();
        assertThat(result.getCancelledBookings()).isZero();
        assertThat(result.getTotalSpent()).isZero();
        assertThat(result.getAverageBookingAmount()).isZero();
        assertThat(output).contains("No bookings found for userId=2, returning empty summary");
    }

    @Test
    void getUserBookingSummary_whenBookingServiceUnavailable_throwsServiceUnavailableAndLogsWarning(CapturedOutput output) {
        Long userId = 3L;

        when(cacheUtils.get("user-service::S1-F3::" + userId)).thenReturn(null);
        when(userRepository.existsById(userId)).thenReturn(true);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user(userId, "Yara")));
        when(bookingServiceClient.getUserBookingSummary(userId)).thenThrow(feignServiceUnavailable());

        assertThatThrownBy(() -> userService.getUserBookingSummary(userId))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage("Booking service temporarily unavailable");

        assertThat(output).contains("Feign call to booking-service failed for userId=3");
    }

    @Test
    void deactivateUser_whenActiveCountIsZero_deactivatesUser() {
        Long userId = 4L;
        User user = user(userId, "Nour");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(bookingServiceClient.getActiveBookingCount(userId)).thenReturn(0);
        when(userRepository.save(user)).thenReturn(user);

        User result = userService.deactivateUser(userId);

        assertThat(result.getStatus()).isEqualTo(UserStatus.DEACTIVATED);
        verify(userRepository).save(user);
    }

    @Test
    void deactivateUser_whenBookingServiceReturnsNotFound_treatsActiveCountAsZero() {
        Long userId = 5L;
        User user = user(userId, "Hana");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(bookingServiceClient.getActiveBookingCount(userId)).thenThrow(feignNotFound());
        when(userRepository.save(user)).thenReturn(user);

        User result = userService.deactivateUser(userId);

        assertThat(result.getStatus()).isEqualTo(UserStatus.DEACTIVATED);
        verify(userRepository).save(user);
    }

    @Test
    void deactivateUser_whenBookingServiceUnavailable_throwsServiceUnavailableAndLogsWarning(CapturedOutput output) {
        Long userId = 6L;

        when(userRepository.findById(userId)).thenReturn(Optional.of(user(userId, "Lina")));
        when(bookingServiceClient.getActiveBookingCount(userId)).thenThrow(feignServiceUnavailable());

        assertThatThrownBy(() -> userService.deactivateUser(userId))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage("Booking service temporarily unavailable");

        assertThat(output).contains("Feign call to booking-service failed for userId=6");
    }

    @Test
    void getTopAttendees_whenBookingServiceReturnsTotals_sortsAndLimitsUsers(CapturedOutput output) {
        User first = user(10L, "First");
        User second = user(11L, "Second");
        LocalDateTime start = LocalDateTime.of(2026, 1, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 1, 31, 23, 59);

        when(userRepository.findAll()).thenReturn(List.of(first, second));
        when(bookingServiceClient.getUserBookingTotal(10L, start.toString(), end.toString()))
                .thenReturn(new BigDecimal("100.00"));
        when(bookingServiceClient.getUserBookingTotal(11L, start.toString(), end.toString()))
                .thenReturn(new BigDecimal("250.00"));

        List<TopAttendeeDTO> result = userService.getTopAttendees(start, end, 1);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getUserId()).isEqualTo(11L);
        assertThat(result.get(0).getTotalSpent()).isEqualTo(250.00);
        assertThat(output).contains("bookingServiceClient.getUserBookingTotal returned successfully");
    }

    @Test
    void getTopAttendees_whenBookingServiceReturnsNotFound_usesZeroTotal() {
        User user = user(12L, "Nada");
        LocalDateTime start = LocalDateTime.of(2026, 1, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 1, 31, 23, 59);

        when(userRepository.findAll()).thenReturn(List.of(user));
        when(bookingServiceClient.getUserBookingTotal(12L, start.toString(), end.toString()))
                .thenThrow(feignNotFound());

        List<TopAttendeeDTO> result = userService.getTopAttendees(start, end, 10);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTotalSpent()).isZero();
    }

    @Test
    void getTopAttendees_whenBookingServiceUnavailable_usesZeroTotalAndLogsWarning(CapturedOutput output) {
        User user = user(13L, "Dina");
        LocalDateTime start = LocalDateTime.of(2026, 1, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 1, 31, 23, 59);

        when(userRepository.findAll()).thenReturn(List.of(user));
        when(bookingServiceClient.getUserBookingTotal(13L, start.toString(), end.toString()))
                .thenThrow(feignServiceUnavailable());

        List<TopAttendeeDTO> result = userService.getTopAttendees(start, end, 10);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTotalSpent()).isZero();
        assertThat(output).contains("Feign call to booking-service failed for userId=13");
    }

    @Test
    void getUsersByCategoryAndMinBookings_whenBookingCountMeetsMinimum_returnsUser() {
        User user = user(20L, "Farah");

        when(userRepository.findUsersByPreference("favoriteCategory", "music")).thenReturn(List.of(user));
        when(bookingServiceClient.getTotalBookingCount(20L, null)).thenReturn(3L);

        List<User> result = userService.getUsersByCategoryAndMinBookings("music", 2);

        assertThat(result).containsExactly(user);
    }

    @Test
    void getUsersByCategoryAndMinBookings_whenBookingServiceReturnsNotFound_usesZeroCount() {
        User user = user(21L, "Reem");

        when(userRepository.findUsersByPreference("favoriteCategory", "music")).thenReturn(List.of(user));
        when(bookingServiceClient.getTotalBookingCount(21L, null)).thenThrow(feignNotFound());

        List<User> result = userService.getUsersByCategoryAndMinBookings("music", 1);

        assertThat(result).isEmpty();
    }

    @Test
    void getUsersByCategoryAndMinBookings_whenBookingServiceUnavailable_usesZeroCountAndLogsWarning(CapturedOutput output) {
        User user = user(22L, "Salma");

        when(userRepository.findUsersByPreference("favoriteCategory", "music")).thenReturn(List.of(user));
        when(bookingServiceClient.getTotalBookingCount(22L, null)).thenThrow(feignServiceUnavailable());

        List<User> result = userService.getUsersByCategoryAndMinBookings("music", 1);

        assertThat(result).isEmpty();
        assertThat(output).contains("Feign call to booking-service failed for userId=22");
    }

    private User user(Long id, String name) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setEmail(name.toLowerCase() + "@example.com");
        user.setPassword("password");
        user.setPhone("010000000" + id);
        user.setRole(UserRole.ATTENDEE);
        user.setStatus(UserStatus.ACTIVE);
        return user;
    }

    private BookingSummaryDTO bookingSummary(
            Long totalBookings,
            Long completedBookings,
            Long cancelledBookings,
            String totalSpent,
            String averageBookingAmount
    ) {
        BookingSummaryDTO summary = new BookingSummaryDTO();
        summary.setTotalBookings(totalBookings);
        summary.setCompletedBookings(completedBookings);
        summary.setCancelledBookings(cancelledBookings);
        summary.setTotalSpent(new BigDecimal(totalSpent));
        summary.setAverageBookingAmount(new BigDecimal(averageBookingAmount));
        return summary;
    }

    private FeignException.NotFound feignNotFound() {
        return (FeignException.NotFound) feignException(404, "Not Found");
    }

    private FeignException feignServiceUnavailable() {
        return feignException(503, "Service Unavailable");
    }

    private FeignException feignException(int status, String reason) {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "/api/bookings/test",
                Map.of(),
                null,
                StandardCharsets.UTF_8,
                null
        );
        Response response = Response.builder()
                .status(status)
                .reason(reason)
                .request(request)
                .build();
        return FeignException.errorStatus("BookingServiceClient#test", response);
    }
}
