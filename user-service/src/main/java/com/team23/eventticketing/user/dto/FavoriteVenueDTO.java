package com.team23.eventticketing.user.dto;

import java.util.Map;

public class FavoriteVenueDTO {

    private String label;
    private String venueName;
    private String location;
    private Integer capacity;
    private Boolean isDefault;
    private Map<String, Object> metadata;

    // Constructor
    public FavoriteVenueDTO(String label, String venueName, String location,
                            Integer capacity, Boolean isDefault,
                            Map<String, Object> metadata) {
        this.label = label;
        this.venueName = venueName;
        this.location = location;
        this.capacity = capacity;
        this.isDefault = isDefault;
        this.metadata = metadata;
    }

    // Getters
    public String getLabel() { return label; }
    public String getVenueName() { return venueName; }
    public String getLocation() { return location; }
    public Integer getCapacity() { return capacity; }
    public Boolean getIsDefault() { return isDefault; }
    public Map<String, Object> getMetadata() { return metadata; }
}