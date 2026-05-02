package com.team23.eventticketing.event.repository;

import com.team23.eventticketing.event.model.EventSearchDocument;
import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface EventSearchRepository extends ElasticsearchRepository<EventSearchDocument, Long> {
}
    // No custom methods - use the built-in ones
}
