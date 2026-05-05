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
        this.totalFavoriteVenues = this.favoriteVenues != null ? this.favoriteVenues.size() : 0;
    }
    private UserProfileDTO() {}
    public static Builder builder() {
        return new Builder();
    }
    public static class Builder {
        private Long userId;
        private String name;
        private String email;
        private String phone;
        private Map<String, Object> preferences;
        private List<FavoriteVenueDTO> favoriteVenues;

        public Builder userId(Long userId) {
            this.userId = userId;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder email(String email) {
            this.email = email;
            return this;
        }

        public Builder phone(String phone) {
            this.phone = phone;
            return this;
        }

        public Builder preferences(Map<String, Object> preferences) {
            this.preferences = preferences;
            return this;
        }

        public Builder favoriteVenues(List<FavoriteVenueDTO> favoriteVenues) {
            this.favoriteVenues = favoriteVenues;
            return this;
        }

        public UserProfileDTO build() {
            UserProfileDTO dto = new UserProfileDTO();
            dto.userId = this.userId;
            dto.name = this.name;
            dto.email = this.email;
            dto.phone = this.phone;
            dto.preferences = this.preferences;
            dto.favoriteVenues = this.favoriteVenues;
            dto.totalFavoriteVenues = favoriteVenues.size();
            return dto;
        }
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