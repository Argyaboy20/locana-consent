package com.locana.repository;

import com.locana.entity.ConsentGrant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConsentGrantRepository extends JpaRepository<ConsentGrant, UUID> {

    @Query("select g from ConsentGrant g where g.ownerId = :ownerId and g.granteeId = :granteeId " +
           "and g.revokedAt is null and (g.validUntil is null or g.validUntil > :now)")
    Optional<ConsentGrant> findActiveGrant(@Param("ownerId") UUID ownerId,
                                           @Param("granteeId") UUID granteeId,
                                           @Param("now") Instant now);

    @Query("select g from ConsentGrant g where g.ownerId = :ownerId " +
           "and g.revokedAt is null and (g.validUntil is null or g.validUntil > :now)")
    List<ConsentGrant> findActiveGranteesOf(@Param("ownerId") UUID ownerId, @Param("now") Instant now);

    @Query("select g from ConsentGrant g where g.granteeId = :granteeId " +
           "and g.revokedAt is null and (g.validUntil is null or g.validUntil > :now)")
    List<ConsentGrant> findActiveOwnersFor(@Param("granteeId") UUID granteeId, @Param("now") Instant now);

    List<ConsentGrant> findByOwnerId(UUID ownerId);
    List<ConsentGrant> findByOwnerIdOrGranteeId(UUID ownerId, UUID granteeId);
    void deleteByOwnerId(UUID ownerId);
    void deleteByGranteeId(UUID granteeId);
}
