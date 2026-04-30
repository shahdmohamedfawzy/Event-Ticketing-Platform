package com.team23.eventticketing.event.adapter;

import com.team23.eventticketing.event.model.Event;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.stereotype.Component;

@Component
public class ElasticsearchHitAdapter {

    // S2-F10 will use this to convert Elasticsearch SearchHits into Event objects/DTOs
    public Event adapt(SearchHit<Event> searchHit) {
        // The adapter extracts the actual content from the ES wrapper
        return searchHit.getContent();
    }
}