package com.team23.eventticketing.event.adapter;

import com.team23.eventticketing.event.model.EventSearchDocument;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.stereotype.Component;

@Component
public class ElasticsearchHitAdapter {

    public EventSearchDocument adapt(SearchHit<EventSearchDocument> searchHit) {
        return searchHit.getContent();
    }
}