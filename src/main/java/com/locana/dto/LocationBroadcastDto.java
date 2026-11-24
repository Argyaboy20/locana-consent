package com.locana.dto;

import java.util.UUID;

public class LocationBroadcastDto {
    private UUID ownerId;
    private double lat;
    private double lng;
    private long ts;

    public LocationBroadcastDto(UUID ownerId, double lat, double lng, long ts) {
        this.ownerId = ownerId;
        this.lat = lat;
        this.lng = lng;
        this.ts = ts;
    }

    public UUID getOwnerId() { return ownerId; }
    public double getLat() { return lat; }
    public double getLng() { return lng; }
    public long getTs() { return ts; }
}
