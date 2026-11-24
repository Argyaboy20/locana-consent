package com.locana.service;

import com.locana.repository.LocationPointRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
public class LocationCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(LocationCleanupJob.class);

    private final LocationPointRepository pointRepo;

    public LocationCleanupJob(LocationPointRepository pointRepo) {
        this.pointRepo = pointRepo;
    }

    /** Tiap jam: hapus titik lokasi yang lebih tua dari 24 jam. Pertama kali jalan 1 menit setelah start. */
    @Scheduled(initialDelay = 60_000, fixedRate = 3_600_000)
    @Transactional
    public void purgeOldPoints() {
        int n = pointRepo.deleteOlderThan(Instant.now().minus(24, ChronoUnit.HOURS));
        if (n > 0) {
            log.info("Hapus {} titik lokasi yang lebih tua dari 24 jam", n);
        }
    }
}