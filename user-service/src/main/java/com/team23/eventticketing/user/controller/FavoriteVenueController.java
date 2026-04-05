package com.team23.eventticketing.user.controller;

import com.team23.eventticketing.user.model.FavoriteVenue;
import com.team23.eventticketing.user.service.FavoriteVenueService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/favorite-venues")
public class FavoriteVenueController {

    private final FavoriteVenueService favoriteVenueService;

    public FavoriteVenueController(FavoriteVenueService favoriteVenueService) {
        this.favoriteVenueService = favoriteVenueService;
    }

    @PostMapping
    public ResponseEntity<FavoriteVenue> createFavoriteVenue(@RequestBody FavoriteVenue venue) {
        FavoriteVenue created = favoriteVenueService.createFavoriteVenue(venue);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<FavoriteVenue> getFavoriteVenueById(@PathVariable Long id) {
        FavoriteVenue venue = favoriteVenueService.getFavoriteVenueById(id);
        return ResponseEntity.ok(venue);
    }

    @GetMapping
    public ResponseEntity<List<FavoriteVenue>> getAllFavoriteVenues() {
        List<FavoriteVenue> venues = favoriteVenueService.getAllFavoriteVenues();
        return ResponseEntity.ok(venues);
    }

    @PutMapping("/{id}")
    public ResponseEntity<FavoriteVenue> updateFavoriteVenue(@PathVariable Long id, @RequestBody FavoriteVenue venue) {
        FavoriteVenue updated = favoriteVenueService.updateFavoriteVenue(id, venue);
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteFavoriteVenue(@PathVariable Long id) {
        favoriteVenueService.deleteFavoriteVenue(id);
        return ResponseEntity.noContent().build();
    }
}
