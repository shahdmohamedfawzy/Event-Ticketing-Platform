package com.team23.eventticketing.user.repository;

import com.team23.eventticketing.user.observer.AuthEvent;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class AuthEventQueryRepository {

    private final MongoTemplate mongoTemplate;

    public AuthEventQueryRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public List<AuthEvent> findByUserId(Long userId, int page, int size) {
        Query query = new Query()
                .addCriteria(Criteria.where("userId").is(userId))
                .with(Sort.by(Sort.Direction.DESC, "timestamp"))
                .skip((long) page * size)
                .limit(size);

        return mongoTemplate.find(query, AuthEvent.class, "auth_events");
    }

    public long countByUserId(Long userId) {
        Query query = new Query()
                .addCriteria(Criteria.where("userId").is(userId));

        return mongoTemplate.count(query, AuthEvent.class, "auth_events");
    }
}