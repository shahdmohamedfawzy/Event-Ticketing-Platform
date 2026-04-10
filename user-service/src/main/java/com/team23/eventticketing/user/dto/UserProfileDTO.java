package com.team23.eventticketing.user.dto;

import java.util.List;
import java.util.Map;

public class UserProfileDTO {

    private Long userId;
    private String name;
    private String email;
    private String phone;
    private Map<String, Object> preferences;
    private List<FavoriteVenueDTO> favoriteVenues;
    private int totalFavoriteVenues;

    public UserProfileDTO(Long userId, String name, String email, String phone,
                          Map<String, Object> preferences,
                          List<FavoriteVenueDTO> favoriteVenues) {

        this.userId = userId;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.preferences = preferences;
        this.favoriteVenues = favoriteVenues;
        this.totalFavoriteVenues = favoriteVenues.size();
    }

    // Getters
    public Long getUserId() { return userId; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public Map<String, Object> getPreferences() { return preferences; }
    public List<FavoriteVenueDTO> getFavoriteVenues() { return favoriteVenues; }
    public int getTotalFavoriteVenues() { return totalFavoriteVenues; }
}