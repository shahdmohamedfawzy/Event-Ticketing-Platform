package com.team23.eventticketing.user.service;

import com.team23.eventticketing.user.model.FavoriteVenue;
import com.team23.eventticketing.user.repository.FavoriteVenueRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import java.util.List;

@Service
public class FavoriteVenueService {

    private final FavoriteVenueRepository favoriteVenueRepository;

    public FavoriteVenueService(FavoriteVenueRepository favoriteVenueRepository) {
        this.favoriteVenueRepository = favoriteVenueRepository;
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
    @Transactional
    public FavoriteVenue updateFavoriteVenue(Long id, FavoriteVenue venue) {
        FavoriteVenue existing = favoriteVenueRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        if (venue.getLabel() != null) {
            existing.setLabel(venue.getLabel());
        }
        if (venue.getVenueName() != null) {
            existing.setVenueName(venue.getVenueName());
        }
        if (venue.getLocation() != null) {
            existing.setLocation(venue.getLocation());
        }
        if (venue.getCapacity() != null) {
            existing.setCapacity(venue.getCapacity());
        }
        if (venue.getIsDefault() != null) {
            existing.setIsDefault(venue.getIsDefault());
        }
        if (venue.getMetadata() != null) {
            existing.setMetadata(venue.getMetadata());
        }

        return favoriteVenueRepository.save(existing);
    }

    @CacheEvict(value = "user-service::favorite-venue", key = "#id")
    @Transactional
    public void deleteFavoriteVenue(Long id) {
        favoriteVenueRepository.deleteById(id);
    }
}
