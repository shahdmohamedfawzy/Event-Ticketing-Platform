package com.team23.eventticketing.contracts.dto;

public class VenueCoordsDTO {
    private Double venueLat;
    private Double venueLon;

    public VenueCoordsDTO() {}

    public Double getVenueLat() { return venueLat; }
    public void setVenueLat(Double venueLat) { this.venueLat = venueLat; }
    public Double getVenueLon() { return venueLon; }
    public void setVenueLon(Double venueLon) { this.venueLon = venueLon; }
}
