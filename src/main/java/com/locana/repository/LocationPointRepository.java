package com.locana.repository;

import com.locana.entity.LocationPoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface LocationPointRepository extends JpaRepository<LocationPoint, UUID> {
    Optional<LocationPoint> findTopByOwnerIdOrderByRecordedAtDesc(UUID ownerId);
    void deleteByOwnerIdAndRecordedAtBefore(UUID ownerId, Instant before);
    void deleteByOwnerId(UUID ownerId);
    @Modifying
    @Query("delete from LocationPoint p where p.recordedAt < :before")
    int deleteOlderThan(@Param("before") Instant before);
}
