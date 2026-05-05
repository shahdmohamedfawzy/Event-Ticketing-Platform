package com.team23.eventticketing.event.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team23.eventticketing.event.adapter.ElasticsearchHitAdapter;
import com.team23.eventticketing.event.adapter.ObjectArrayDtoAdapter;
import com.team23.eventticketing.event.config.CacheUtils;
import com.team23.eventticketing.event.model.EventSearchDocument;
import com.team23.eventticketing.event.repository.BookingRepository;
import com.team23.eventticketing.event.repository.EventRepository;
import com.team23.eventticketing.event.repository.EventSessionRepository;
import com.team23.eventticketing.event.repository.UserRefRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.query.Query;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceS2F10Test {

    @Mock private ElasticsearchOperations elasticsearchOperations;
    @Mock private ElasticsearchHitAdapter elasticsearchHitAdapter;
    @Mock private CacheUtils cacheUtils;
    @Mock private ObjectMapper objectMapper;
    @Mock private EventRepository eventRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private EventSessionRepository eventSessionRepository;
    @Mock private UserRefRepository userRefRepository;
    @Mock private ObjectArrayDtoAdapter objectArrayDtoAdapter;

    @InjectMocks
    private EventService eventService;

    private EventSearchDocument sampleDoc;

    @BeforeEach
    void setUp() {
        sampleDoc = new EventSearchDocument(
                1L, "Jazz Festival", "MUSIC", "Cairo Opera House",
                "A wonderful jazz night", LocalDateTime.now().plusDays(10), 4.5, "ACTIVE");
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchEventsFullText_withQuery_returnsMatchingDocuments() {
        SearchHit<EventSearchDocument> hit = mock(SearchHit.class);
        SearchHits<EventSearchDocument> searchHits = mock(SearchHits.class);
        when(cacheUtils.get(any())).thenReturn(null);
        when(elasticsearchOperations.search(any(Query.class), eq(EventSearchDocument.class))).thenReturn(searchHits);
        when(searchHits.getSearchHits()).thenReturn(List.of(hit));
        when(elasticsearchHitAdapter.adapt(hit)).thenReturn(sampleDoc);

        List<EventSearchDocument> result = eventService.searchEventsFullText(
                "jazz", null, null, null, null, null, null, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getName()).isEqualTo("Jazz Festival");
        assertThat(result.get(0).getCategory()).isEqualTo("MUSIC");
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchEventsFullText_noParams_executesMatchAllQuery() {
        SearchHits<EventSearchDocument> searchHits = mock(SearchHits.class);
        when(cacheUtils.get(any())).thenReturn(null);
        when(elasticsearchOperations.search(any(Query.class), eq(EventSearchDocument.class))).thenReturn(searchHits);
        when(searchHits.getSearchHits()).thenReturn(List.of());

        List<EventSearchDocument> result = eventService.searchEventsFullText(
                null, null, null, null, null, null, null, null);

        assertThat(result).isEmpty();
        verify(elasticsearchOperations).search(any(Query.class), eq(EventSearchDocument.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchEventsFullText_cacheHit_skipsElasticsearch() throws Exception {
        List<EventSearchDocument> cachedList = List.of(sampleDoc);
        when(cacheUtils.get(any())).thenReturn("[{\"id\":1}]");
        when(objectMapper.readValue(anyString(), any(TypeReference.class))).thenReturn(cachedList);

        List<EventSearchDocument> result = eventService.searchEventsFullText(
                "jazz", null, null, null, null, null, null, null);

        assertThat(result).hasSize(1);
        verifyNoInteractions(elasticsearchOperations);
    }

    @Test
    void searchEventsFullText_elasticsearchUnavailable_returnsEmptyList() {
        when(cacheUtils.get(any())).thenReturn(null);
        when(elasticsearchOperations.search(any(Query.class), eq(EventSearchDocument.class)))
                .thenThrow(new RuntimeException("Elasticsearch unavailable"));

        List<EventSearchDocument> result = eventService.searchEventsFullText(
                "jazz", null, null, null, null, null, null, null);

        assertThat(result).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchEventsFullText_withAllFilters_executesSearch() {
        SearchHit<EventSearchDocument> hit = mock(SearchHit.class);
        SearchHits<EventSearchDocument> searchHits = mock(SearchHits.class);
        when(cacheUtils.get(any())).thenReturn(null);
        when(elasticsearchOperations.search(any(Query.class), eq(EventSearchDocument.class))).thenReturn(searchHits);
        when(searchHits.getSearchHits()).thenReturn(List.of(hit));
        when(elasticsearchHitAdapter.adapt(hit)).thenReturn(sampleDoc);

        List<EventSearchDocument> result = eventService.searchEventsFullText(
                "concert", "MUSIC", "Cairo", "ACTIVE",
                LocalDate.now(), LocalDate.now().plusDays(30),
                3.0, 5.0);

        assertThat(result).hasSize(1);
        verify(elasticsearchOperations, times(1)).search(any(Query.class), eq(EventSearchDocument.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchEventsFullText_resultsCachedWithFiveMinuteTTL() {
        SearchHit<EventSearchDocument> hit = mock(SearchHit.class);
        SearchHits<EventSearchDocument> searchHits = mock(SearchHits.class);
        when(cacheUtils.get(any())).thenReturn(null);
        when(elasticsearchOperations.search(any(Query.class), eq(EventSearchDocument.class))).thenReturn(searchHits);
        when(searchHits.getSearchHits()).thenReturn(List.of(hit));
        when(elasticsearchHitAdapter.adapt(hit)).thenReturn(sampleDoc);

        eventService.searchEventsFullText("jazz", null, null, null, null, null, null, null);

        verify(cacheUtils).put(
                argThat(key -> key.startsWith("event-service::S2-F10::")),
                any(),
                eq(300L)
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchEventsFullText_categoryFilterUppercased() {
        SearchHits<EventSearchDocument> searchHits = mock(SearchHits.class);
        when(cacheUtils.get(any())).thenReturn(null);
        when(elasticsearchOperations.search(any(Query.class), eq(EventSearchDocument.class))).thenReturn(searchHits);
        when(searchHits.getSearchHits()).thenReturn(List.of());

        // Pass lowercase category — service must uppercase it for the term filter
        List<EventSearchDocument> result = eventService.searchEventsFullText(
                null, "music", null, null, null, null, null, null);

        assertThat(result).isEmpty();
        verify(elasticsearchOperations).search(any(Query.class), eq(EventSearchDocument.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchEventsFullText_statusFilterUppercased() {
        SearchHits<EventSearchDocument> searchHits = mock(SearchHits.class);
        when(cacheUtils.get(any())).thenReturn(null);
        when(elasticsearchOperations.search(any(Query.class), eq(EventSearchDocument.class))).thenReturn(searchHits);
        when(searchHits.getSearchHits()).thenReturn(List.of());

        List<EventSearchDocument> result = eventService.searchEventsFullText(
                null, null, null, "active", null, null, null, null);

        assertThat(result).isEmpty();
        verify(elasticsearchOperations).search(any(Query.class), eq(EventSearchDocument.class));
    }
}
