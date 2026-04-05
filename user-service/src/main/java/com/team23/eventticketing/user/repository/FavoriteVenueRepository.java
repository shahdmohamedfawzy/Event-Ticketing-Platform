package com.team23.eventticketing.user.repository;

import com.team23.eventticketing.user.model.FavoriteVenue;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FavoriteVenueRepository extends JpaRepository<FavoriteVenue, Long> {
}
