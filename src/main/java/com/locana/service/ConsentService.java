package com.locana.service;

import com.locana.entity.ConsentGrant;
import com.locana.entity.ConsentRequest;
import com.locana.repository.ConsentGrantRepository;
import com.locana.repository.ConsentRequestRepository;
import com.locana.entity.User;
import com.locana.repository.UserRepository;
import com.locana.repository.LocationPointRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ConsentService {

    private final ConsentRequestRepository requestRepo;
    private final ConsentGrantRepository grantRepo;
    private final UserRepository userRepo;
    private final LocationPointRepository pointRepo;
    private final SimpMessagingTemplate messagingTemplate;

    public ConsentService(ConsentRequestRepository requestRepo,
                           ConsentGrantRepository grantRepo,
                           UserRepository userRepo,
                           LocationPointRepository pointRepo,
                           SimpMessagingTemplate messagingTemplate) {
        this.requestRepo = requestRepo;
        this.grantRepo = grantRepo;
        this.userRepo = userRepo;
        this.pointRepo = pointRepo;
        this.messagingTemplate = messagingTemplate;
    }

    /** Pemantau mengajukan permintaan ke target (Pemilik). */
    public ConsentRequest createRequest(UUID requesterId, UUID targetId) {
        if (requesterId.equals(targetId)) {
            throw new IllegalArgumentException("Tidak bisa mengajukan ke diri sendiri");
        }
        ConsentRequest req = new ConsentRequest();
        req.setRequesterId(requesterId);
        req.setTargetId(targetId);
        req.setRequestedAt(Instant.now());
        req.setExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS)); // auto-expire kalau tak direspons
        ConsentRequest saved = requestRepo.save(req);

        // notifikasi real-time ke calon Pemilik
        String requesterUsername = userRepo.findById(requesterId)
                .map(User::getUsername).orElse("Pengguna");
        messagingTemplate.convertAndSend(
                "/topic/consent." + targetId,
                Map.of("type", "NEW_REQUEST", "requestId", saved.getId(),
                       "requesterId", requesterId, "requesterUsername", requesterUsername)
        );
        return saved;
    }

    /** Pemilik merespons permintaan: approve/reject + durasi (hanya berlaku bila approve). */
    public void respond(UUID targetId, UUID requestId, boolean approve, Integer durationMinutes) {
        ConsentRequest req = requestRepo.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Permintaan tidak ditemukan"));

        if (!req.getTargetId().equals(targetId)) {
            throw new SecurityException("Bukan permintaan untuk kamu");
        }
        if (req.getStatus() != ConsentRequest.Status.PENDING) {
            throw new IllegalStateException("Permintaan sudah direspons sebelumnya");
        }

        req.setRespondedAt(Instant.now());
        req.setStatus(approve ? ConsentRequest.Status.APPROVED : ConsentRequest.Status.REJECTED);
        requestRepo.save(req);

        if (approve) {
            ConsentGrant grant = new ConsentGrant();
            grant.setOwnerId(targetId);
            grant.setGranteeId(req.getRequesterId());
            grant.setValidFrom(Instant.now());
            if (durationMinutes != null) {
                grant.setValidUntil(Instant.now().plus(durationMinutes, ChronoUnit.MINUTES));
            } // null => sampai dicabut manual
            grantRepo.save(grant);
        }

        messagingTemplate.convertAndSend(
                "/topic/consent." + req.getRequesterId(),
                Map.of("type", approve ? "APPROVED" : "REJECTED", "ownerId", targetId)
        );
    }

    /** Pemilik mencabut izin seorang pemantau tertentu. */
    @Transactional
    public void revoke(UUID ownerId, UUID grantId) {
        ConsentGrant grant = grantRepo.findById(grantId)
                .orElseThrow(() -> new IllegalArgumentException("Izin tidak ditemukan"));
        if (!grant.getOwnerId().equals(ownerId)) {
            throw new SecurityException("Bukan izin milikmu untuk dicabut");
        }
        grant.setRevokedAt(Instant.now());
        grantRepo.save(grant);

        // tidak ada pemantau aktif lagi -> hapus semua titik lokasi pemilik
        if (grantRepo.findActiveGranteesOf(ownerId, Instant.now()).isEmpty()) {
            pointRepo.deleteByOwnerId(ownerId);
        }

        messagingTemplate.convertAndSend(
                "/topic/consent." + grant.getGranteeId(),
                Map.of("type", "REVOKED", "ownerId", ownerId)
        );
    }

    public boolean hasActiveGrant(UUID ownerId, UUID granteeId) {
        return grantRepo.findActiveGranteesOf(ownerId, Instant.now()).stream()
                .anyMatch(g -> g.getGranteeId().equals(granteeId));
    }

    /** Permintaan yang masih menunggu jawaban pemilik dan belum kedaluwarsa. */
    public List<ConsentRequest> pendingFor(UUID targetId) {
        Instant now = Instant.now();
        return requestRepo.findByTargetIdAndStatus(targetId, ConsentRequest.Status.PENDING).stream()
                .filter(r -> r.getExpiresAt().isAfter(now))
                .toList();
    }

    public List<ConsentGrant> activeGranteesOf(UUID ownerId) {
        return grantRepo.findActiveGranteesOf(ownerId, Instant.now());
    }

    public List<ConsentGrant> activeOwnersFor(UUID granteeId) {
        return grantRepo.findActiveOwnersFor(granteeId, Instant.now());
    }

    /**
     * Satu kejadian di riwayat. direction: "OUT" = aku sebagai pemantau, "IN" = aku sebagai pemilik lokasi.
     * durationMinutes hanya terisi untuk APPROVED yang punya batas waktu (null = sampai dicabut).
     */
    public record HistoryEvent(String type, String direction, UUID otherId, Instant at, Long durationMinutes) {}

    /** Riwayat kejadian izin yang melibatkan user ini, terbaru dulu, maksimal 100. */
    public List<HistoryEvent> history(UUID me) {
        Instant now = Instant.now();
        List<HistoryEvent> out = new ArrayList<>();

        for (ConsentRequest r : requestRepo.findByRequesterIdOrTargetId(me, me)) {
            boolean iAmRequester = r.getRequesterId().equals(me);
            String dir = iAmRequester ? "OUT" : "IN";
            UUID other = iAmRequester ? r.getTargetId() : r.getRequesterId();

            out.add(new HistoryEvent(iAmRequester ? "REQUEST_SENT" : "REQUEST_RECEIVED",
                    dir, other, r.getRequestedAt(), null));

            if (r.getStatus() == ConsentRequest.Status.REJECTED && r.getRespondedAt() != null) {
                out.add(new HistoryEvent("REJECTED", dir, other, r.getRespondedAt(), null));
            } else if ((r.getStatus() == ConsentRequest.Status.PENDING
                    || r.getStatus() == ConsentRequest.Status.EXPIRED)
                    && r.getExpiresAt().isBefore(now)) {
                out.add(new HistoryEvent("REQUEST_EXPIRED", dir, other, r.getExpiresAt(), null));
            }
            // status APPROVED dicatat lewat izinnya (di bawah) supaya durasinya ikut terbawa
        }

        for (ConsentGrant g : grantRepo.findByOwnerIdOrGranteeId(me, me)) {
            boolean iAmOwner = g.getOwnerId().equals(me);
            String dir = iAmOwner ? "IN" : "OUT";
            UUID other = iAmOwner ? g.getGranteeId() : g.getOwnerId();

            Long minutes = g.getValidUntil() == null ? null
                    : Duration.between(g.getValidFrom(), g.getValidUntil()).toMinutes();
            out.add(new HistoryEvent("APPROVED", dir, other, g.getValidFrom(), minutes));

            if (g.getRevokedAt() != null) {
                out.add(new HistoryEvent("GRANT_REVOKED", dir, other, g.getRevokedAt(), null));
            } else if (g.getValidUntil() != null && g.getValidUntil().isBefore(now)) {
                out.add(new HistoryEvent("GRANT_EXPIRED", dir, other, g.getValidUntil(), null));
            }
        }

        return out.stream()
                .sorted(Comparator.comparing(HistoryEvent::at).reversed())
                .limit(100)
                .toList();
    }
}
