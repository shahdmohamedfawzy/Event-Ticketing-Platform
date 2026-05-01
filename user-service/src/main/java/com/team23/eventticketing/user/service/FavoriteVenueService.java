package com.team23.eventticketing.user.service;

import com.team23.eventticketing.user.config.CacheUtils;
import com.team23.eventticketing.user.model.FavoriteVenue;
import com.team23.eventticketing.user.observer.EntityObserver;
import com.team23.eventticketing.user.observer.MongoEventLogger;
import com.team23.eventticketing.user.repository.FavoriteVenueRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class FavoriteVenueService {

    private final FavoriteVenueRepository favoriteVenueRepository;
    private final CacheUtils cacheUtils;

    // GoF Observer subject
    private final List<EntityObserver> observers = new CopyOnWriteArrayList<>();

    public FavoriteVenueService(FavoriteVenueRepository favoriteVenueRepository,
                                CacheUtils cacheUtils,
                                MongoEventLogger mongoEventLogger) {
        this.favoriteVenueRepository = favoriteVenueRepository;
        this.cacheUtils = cacheUtils;
        this.observers.add(mongoEventLogger);
    }

    public void register(EntityObserver observer) { observers.add(observer); }
    public void unregister(EntityObserver observer) { observers.remove(observer); }
    public void notifyObservers(String eventType, Object payload) {
        for (EntityObserver observer : observers) {
            observer.onEvent(eventType, payload);
        }
    }

    @Transactional
    public FavoriteVenue createFavoriteVenue(FavoriteVenue venue) {
        return favoriteVenueRepository.save(venue);
    }

    @Cacheable(value = "user-service::favorite-venue", key = "#id")
    public FavoriteVenue getFavoriteVenueById(Long id) {
        return favoriteVenueRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<FavoriteVenue> getAllFavoriteVenues() {
        return favoriteVenueRepository.findAll();
    }

    @CacheEvict(value = "user-service::favorite-venue", key = "#id")
    //  added Observer + cache invalidation
    @Transactional
    public FavoriteVenue updateFavoriteVenue(Long id, FavoriteVenue venue) {
        FavoriteVenue existing = favoriteVenueRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        if (venue.getLabel() != null) existing.setLabel(venue.getLabel());
        if (venue.getVenueName() != null) existing.setVenueName(venue.getVenueName());
        if (venue.getLocation() != null) existing.setLocation(venue.getLocation());
        if (venue.getCapacity() != null) existing.setCapacity(venue.getCapacity());
        if (venue.getIsDefault() != null) existing.setIsDefault(venue.getIsDefault());
        if (venue.getMetadata() != null) existing.setMetadata(venue.getMetadata());

        FavoriteVenue saved = favoriteVenueRepository.save(existing);

        // Observer — after successful PG save
        Map<String, Object> payload = new HashMap<>();
        payload.put("venueId", id);
        notifyObservers("VENUE_UPDATED", payload);

        // Cache invalidation
        cacheUtils.evict("user-service::favorite-venue::" + id);
        cacheUtils.evictByPattern("user-service::S1-F8::*");

        return saved;
    }

    @CacheEvict(value = "user-service::favorite-venue", key = "#id")
    // added Observer + cache invalidation
    @Transactional
    public void deleteFavoriteVenue(Long id) {
        if (!favoriteVenueRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Venue not found");
        }

        // Observer before delete so id is still valid
        Map<String, Object> payload = new HashMap<>();
        payload.put("venueId", id);
        notifyObservers("VENUE_DELETED", payload);

        // Cache invalidation
        cacheUtils.evict("user-service::favorite-venue::" + id);
        cacheUtils.evictByPattern("user-service::S1-F8::*");

        favoriteVenueRepository.deleteById(id);
    }
}