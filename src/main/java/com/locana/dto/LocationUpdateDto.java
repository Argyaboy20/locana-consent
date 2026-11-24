package com.locana.dto;

public class LocationUpdateDto {
    private double lat;
    private double lng;
    private Double accuracy;
    private long ts;

    public double getLat() { return lat; }
    public void setLat(double lat) { this.lat = lat; }
    public double getLng() { return lng; }
    public void setLng(double lng) { this.lng = lng; }
    public Double getAccuracy() { return accuracy; }
    public void setAccuracy(Double accuracy) { this.accuracy = accuracy; }
    public long getTs() { return ts; }
    public void setTs(long ts) { this.ts = ts; }
}
