package com.locana.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/**
 * Izin aktif: granteeId (pemantau) boleh melihat lokasi ownerId (pemilik),
 * searah, selama validUntil belum lewat dan revokedAt masih null.
 */
@Entity
@Table(name = "consent_grants")
public class ConsentGrant {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "grantee_id", nullable = false)
    private UUID granteeId;

    @Column(name = "valid_from", nullable = false)
    private Instant validFrom = Instant.now();

    // null = berlaku sampai dicabut manual
    @Column(name = "valid_until")
    private Instant validUntil;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    public boolean isActive(Instant now) {
        if (revokedAt != null) return false;
        if (validUntil != null && now.isAfter(validUntil)) return false;
        return true;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
    public UUID getGranteeId() { return granteeId; }
    public void setGranteeId(UUID granteeId) { this.granteeId = granteeId; }
    public Instant getValidFrom() { return validFrom; }
    public void setValidFrom(Instant validFrom) { this.validFrom = validFrom; }
    public Instant getValidUntil() { return validUntil; }
    public void setValidUntil(Instant validUntil) { this.validUntil = validUntil; }
    public Instant getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Instant revokedAt) { this.revokedAt = revokedAt; }
}
