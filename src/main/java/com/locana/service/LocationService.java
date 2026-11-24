package com.locana.service;

import com.locana.dto.LocationBroadcastDto;
import com.locana.dto.LocationUpdateDto;
import com.locana.entity.ConsentGrant;
import com.locana.entity.LocationPoint;
import com.locana.repository.LocationPointRepository;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class LocationService {

    private static final GeometryFactory GF = new GeometryFactory(new PrecisionModel(), 4326);

    private final LocationPointRepository pointRepo;
    private final ConsentService consentService;
    private final SimpMessagingTemplate messagingTemplate;

    public LocationService(LocationPointRepository pointRepo,
                            ConsentService consentService,
                            SimpMessagingTemplate messagingTemplate) {
        this.pointRepo = pointRepo;
        this.consentService = consentService;
        this.messagingTemplate = messagingTemplate;
    }

    /**
     * Dipanggil saat device Pemilik kirim titik GPS baru.
     * Hanya disimpan & disiarkan kalau owner punya minimal satu grant aktif
     * (kalau tidak ada yang memantau, tidak perlu simpan data lokasi sama sekali).
     */
    public void handleIncoming(UUID ownerId, LocationUpdateDto dto) {
        List<ConsentGrant> activeGrantees = consentService.activeGranteesOf(ownerId);
        if (activeGrantees.isEmpty()) {
            return; // tidak ada consent aktif -> tidak simpan, tidak siarkan
        }

        LocationPoint point = new LocationPoint();
        point.setOwnerId(ownerId);
        point.setGeom(GF.createPoint(new Coordinate(dto.getLng(), dto.getLat())));
        point.setAccuracy(dto.getAccuracy());
        pointRepo.save(point);

        LocationBroadcastDto out = new LocationBroadcastDto(ownerId, dto.getLat(), dto.getLng(), dto.getTs());
        // kirim hanya ke pemantau yang izinnya aktif saat ini (satu topic per pemantau)
        Set<UUID> penerima = new HashSet<>();
        for (ConsentGrant g : activeGrantees) {
            penerima.add(g.getGranteeId());
        }
        for (UUID granteeId : penerima) {
            messagingTemplate.convertAndSend("/topic/location." + ownerId + "." + granteeId, out);
        }
    }

    /** Dipanggil saat grant dicabut/kedaluwarsa: hapus histori titik milik owner itu. */
    public void purgeHistory(UUID ownerId) {
        pointRepo.deleteByOwnerId(ownerId);
    }
}
