package com.team23.eventticketing.user.repository;

import com.team23.eventticketing.user.observer.AuthEvent;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import com.team23.eventticketing.user.observer.AuthEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuthEventRepository extends MongoRepository<AuthEvent, String> {

    // Finds all events for a user, sorted newest first (used by S1-F12)
    List<AuthEvent> findByUserIdOrderByTimestampDesc(Long userId);
    Page<AuthEvent> findByUserIdOrderByTimestampDesc(Long userId, Pageable pageable);

    long countByUserId(Long userId);
}