package com.locana.service;

import com.locana.entity.ConsentGrant;
import com.locana.entity.ConsentRequest;
import com.locana.repository.ConsentGrantRepository;
import com.locana.repository.ConsentRequestRepository;
import com.locana.repository.LocationPointRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Jalan tiap menit: tandai ConsentRequest yang tak direspons sebagai EXPIRED,
 * dan hapus histori LocationPoint milik owner yang grant-nya sudah tidak ada
 * yang aktif (sesuai kebijakan retensi: data lokasi tidak disimpan tanpa consent aktif).
 */
@Component
public class CleanupScheduler {

    private final ConsentRequestRepository requestRepo;
    private final ConsentGrantRepository grantRepo;
    private final LocationPointRepository pointRepo;

    public CleanupScheduler(ConsentRequestRepository requestRepo,
                             ConsentGrantRepository grantRepo,
                             LocationPointRepository pointRepo) {
        this.requestRepo = requestRepo;
        this.grantRepo = grantRepo;
        this.pointRepo = pointRepo;
    }

    @Scheduled(fixedRate = 60_000)
    public void expireOldRequests() {
        Instant now = Instant.now();
        for (ConsentRequest req : requestRepo.findAll()) {
            if (req.getStatus() == ConsentRequest.Status.PENDING && now.isAfter(req.getExpiresAt())) {
                req.setStatus(ConsentRequest.Status.EXPIRED);
                requestRepo.save(req);
            }
        }
    }

    @Scheduled(fixedRate = 60_000)
    public void purgeLocationsWithoutActiveConsent() {
        Instant now = Instant.now();
        for (ConsentGrant grant : grantRepo.findAll()) {
            boolean justExpired = grant.getRevokedAt() == null
                    && grant.getValidUntil() != null
                    && now.isAfter(grant.getValidUntil());
            if (justExpired && grantRepo.findActiveGranteesOf(grant.getOwnerId(), now).isEmpty()) {
                pointRepo.deleteByOwnerId(grant.getOwnerId());
            }
        }
    }
}
