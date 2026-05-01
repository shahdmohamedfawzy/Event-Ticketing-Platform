package com.team23.eventticketing.booking.dto;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mirrors MS2 §3.5 grader-style reflection checks for the booking-service
 * Builder retrofit (S3-F3, S3-F6, S3-F9), plus a behavioural smoke test that
 * the constructed DTO carries every field it was built with.
 */
class BuilderRetrofitTest {

    @Test
    void bookingCostEstimateDtoHasBuilder() throws Exception {
        assertHasBuilder(BookingCostEstimateDTO.class);

        BookingCostEstimateDTO dto = BookingCostEstimateDTO.builder()
                .ticketCost(100.0)
                .serviceFee(15.0)
                .estimatedTotal(115.0)
                .demandMultiplier(1.0)
                .build();

        assertEquals(100.0, dto.getTicketCost());
        assertEquals(15.0, dto.getServiceFee());
        assertEquals(115.0, dto.getEstimatedTotal());
        assertEquals(1.0, dto.getDemandMultiplier());
    }

    @Test
    void bookingAnalyticsDtoHasBuilder() throws Exception {
        assertHasBuilder(BookingAnalyticsDTO.class);

        BookingAnalyticsDTO dto = BookingAnalyticsDTO.builder()
                .totalBookings(10L)
                .completedBookings(7L)
                .cancelledBookings(2L)
                .totalRevenue(1500.0)
                .averageBookingAmount(214.28)
                .completionRate(70.0)
                .build();

        assertEquals(10L, dto.getTotalBookings());
        assertEquals(7L, dto.getCompletedBookings());
        assertEquals(2L, dto.getCancelledBookings());
        assertEquals(1500.0, dto.getTotalRevenue());
        assertEquals(214.28, dto.getAverageBookingAmount());
        assertEquals(70.0, dto.getCompletionRate());
    }

    @Test
    void bookingDetailsDtoHasBuilder() throws Exception {
        assertHasBuilder(BookingDetailsDTO.class);

        BookingDetailsDTO dto = BookingDetailsDTO.builder()
                .bookingId(42L)
                .userId(7L)
                .eventId(13L)
                .status("CONFIRMED")
                .totalAmount(250.0)
                .metadata(Map.of("source", "web"))
                .items(List.of())
                .totalItems(0)
                .confirmedItems(0L)
                .build();

        assertEquals(42L, dto.getBookingId());
        assertEquals(7L, dto.getUserId());
        assertEquals(13L, dto.getEventId());
        assertEquals("CONFIRMED", dto.getStatus());
        assertEquals(250.0, dto.getTotalAmount());
        assertEquals(Map.of("source", "web"), dto.getMetadata());
        assertEquals(List.of(), dto.getItems());
        assertEquals(0, dto.getTotalItems());
        assertEquals(0L, dto.getConfirmedItems());
    }

    @Test
    void bookingAnalyticsDashboardDtoHasBuilder() throws Exception {
        // Sanity: the M2 dashboard DTO already had Builder pre-Unit-3; verifies the
        // grader contract holds for it too.
        assertHasBuilder(BookingAnalyticsDashboardDTO.class);
    }

    @Test
    void unsetBuilderFieldsRemainAtDefaults() {
        // A partial Builder must produce a DTO whose unset fields are at JVM defaults,
        // not throw or silently default to a hidden value.
        BookingDetailsDTO dto = BookingDetailsDTO.builder()
                .bookingId(1L)
                .build();
        assertEquals(1L, dto.getBookingId());
        assertEquals(null, dto.getUserId());
        assertEquals(null, dto.getStatus());
        assertEquals(0, dto.getTotalItems());
        assertEquals(0L, dto.getConfirmedItems());
    }

    /**
     * Asserts the §3.5 grader-style contract:
     *   - public static no-arg builder() method
     *   - return type is a static inner Builder class on the DTO
     *   - chaining setters return the Builder type
     *   - build() returns the DTO type
     */
    private static void assertHasBuilder(Class<?> dtoClass) throws Exception {
        Method builder = dtoClass.getDeclaredMethod("builder");
        assertTrue(Modifier.isPublic(builder.getModifiers()),
                dtoClass.getSimpleName() + ".builder() must be public");
        assertTrue(Modifier.isStatic(builder.getModifiers()),
                dtoClass.getSimpleName() + ".builder() must be static");

        Class<?> builderClass = builder.getReturnType();
        assertNotNull(builderClass);
        assertEquals(dtoClass, builderClass.getEnclosingClass(),
                "Builder must be a static inner class on the DTO");
        assertTrue(Modifier.isStatic(builderClass.getModifiers()),
                "Builder must be a static nested class");

        Method build = builderClass.getDeclaredMethod("build");
        assertEquals(dtoClass, build.getReturnType(),
                "Builder.build() must return the DTO type");

        // At least one fluent setter exists and returns the Builder type.
        boolean foundFluentSetter = false;
        for (Method m : builderClass.getDeclaredMethods()) {
            if (!m.getName().equals("build")
                    && m.getParameterCount() == 1
                    && m.getReturnType() == builderClass
                    && Modifier.isPublic(m.getModifiers())) {
                foundFluentSetter = true;
                break;
            }
        }
        assertTrue(foundFluentSetter,
                "Builder must expose at least one fluent (returns-this) setter");
    }
}
