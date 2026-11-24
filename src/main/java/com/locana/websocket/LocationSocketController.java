package com.locana.websocket;

import com.locana.config.WebSocketConfig;
import com.locana.dto.ConsentRespondDto;
import com.locana.dto.LocationUpdateDto;
import com.locana.service.ConsentService;
import com.locana.service.LocationService;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;

import java.util.UUID;

@Controller
public class LocationSocketController {

    private final LocationService locationService;
    private final ConsentService consentService;

    public LocationSocketController(LocationService locationService, ConsentService consentService) {
        this.locationService = locationService;
        this.consentService = consentService;
    }

    /** Device Pemilik kirim titik GPS baru ke /app/location.update */
    @MessageMapping("/location.update")
    public void onLocationUpdate(LocationUpdateDto dto, SimpMessageHeaderAccessor accessor) {
        UUID ownerId = currentUserId(accessor);
        locationService.handleIncoming(ownerId, dto);
    }

    /** Pemilik approve/reject permintaan via /app/consent.respond */
    @MessageMapping("/consent.respond")
    public void onConsentRespond(ConsentRespondDto dto, SimpMessageHeaderAccessor accessor) {
        UUID targetId = currentUserId(accessor);
        consentService.respond(targetId, dto.getRequestId(), dto.isApprove(), dto.getDurationMinutes());
    }

    private UUID currentUserId(SimpMessageHeaderAccessor accessor) {
        Object userId = accessor.getSessionAttributes().get(WebSocketConfig.ATTR_USER_ID);
        if (userId == null) throw new SecurityException("Tidak terautentikasi");
        return (UUID) userId;
    }
}
