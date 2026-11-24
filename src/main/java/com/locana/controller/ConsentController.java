package com.locana.controller;

import com.locana.entity.ConsentGrant;
import com.locana.entity.ConsentRequest;
import com.locana.repository.UserRepository;
import com.locana.service.ConsentService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.locana.entity.User;
import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@RestController
@RequestMapping("/api/consent")
public class ConsentController {

    private final ConsentService consentService;
    private final UserRepository userRepository;

    public ConsentController(ConsentService consentService, UserRepository userRepository) {
        this.consentService = consentService;
        this.userRepository = userRepository;
    }

    public record RequestByUsername(String targetUsername) {}

    /** Bentuk data izin yang dikirim ke browser (sudah membawa username). */
    public record GrantView(UUID id, UUID ownerId, String ownerUsername,
                            UUID granteeId, String granteeUsername,
                            Instant validFrom, Instant validUntil) {}

    private List<GrantView> toViews(List<ConsentGrant> grants) {
        Set<UUID> ids = grants.stream()
                .flatMap(g -> Stream.of(g.getOwnerId(), g.getGranteeId()))
                .collect(Collectors.toSet());
        Map<UUID, String> names = userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, User::getUsername));
        return grants.stream()
                .map(g -> new GrantView(
                        g.getId(),
                        g.getOwnerId(), names.getOrDefault(g.getOwnerId(), "Akun dihapus"),
                        g.getGranteeId(), names.getOrDefault(g.getGranteeId(), "Akun dihapus"),
                        g.getValidFrom(), g.getValidUntil()))
                .toList();
    }

    /** Pemantau mengajukan permintaan ke target by username. */
    @PostMapping("/request")
    public Map<String, String> request(@AuthenticationPrincipal UUID requesterId,
                                        @RequestBody RequestByUsername body) {
        UUID targetId = userRepository.findByUsername(body.targetUsername())
                .orElseThrow(() -> new IllegalArgumentException("User tidak ditemukan"))
                .getId();
        var saved = consentService.createRequest(requesterId, targetId);
        return Map.of("requestId", saved.getId().toString(), "status", saved.getStatus().name());
    }

    /** Pemilik mencabut izin seorang pemantau. */
    @PostMapping("/grants/{grantId}/revoke")
    public void revoke(@AuthenticationPrincipal UUID ownerId, @PathVariable UUID grantId) {
        consentService.revoke(ownerId, grantId);
    }

    /** Daftar pemantau yang sedang aktif memantau saya (Pemilik). */
    @GetMapping("/grants/outgoing-to-me")
    public List<GrantView> whoIsWatchingMe(@AuthenticationPrincipal UUID ownerId) {
        return toViews(consentService.activeGranteesOf(ownerId));
    }

    /** Daftar pemilik yang izinnya aktif untuk saya pantau. */
    @GetMapping("/grants/i-can-watch")
    public List<GrantView> whomICanWatch(@AuthenticationPrincipal UUID granteeId) {
        return toViews(consentService.activeOwnersFor(granteeId));
    }

    public record IncomingRequestView(UUID requestId, UUID requesterId,
                                      String requesterUsername, Instant requestedAt) {}

    /** Permintaan pantau yang masuk ke saya dan belum dijawab. */
    @GetMapping("/requests/incoming")
    public List<IncomingRequestView> incomingRequests(@AuthenticationPrincipal UUID targetId) {
        List<ConsentRequest> pending = consentService.pendingFor(targetId);
        Set<UUID> ids = pending.stream().map(ConsentRequest::getRequesterId).collect(Collectors.toSet());
        Map<UUID, String> names = userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, User::getUsername));
        return pending.stream()
                .map(r -> new IncomingRequestView(r.getId(), r.getRequesterId(),
                        names.getOrDefault(r.getRequesterId(), "Akun dihapus"), r.getRequestedAt()))
                .toList();
    }

    public record HistoryView(String type, String direction, UUID otherId, String otherUsername,
                              Instant at, Long durationMinutes) {}

    /** Riwayat kejadian izin milik saya (terbaru dulu, maksimal 100). */
    @GetMapping("/history")
    public List<HistoryView> history(@AuthenticationPrincipal UUID me) {
        List<ConsentService.HistoryEvent> events = consentService.history(me);
        Set<UUID> ids = events.stream().map(ConsentService.HistoryEvent::otherId).collect(Collectors.toSet());
        Map<UUID, String> names = userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, User::getUsername));
        return events.stream()
                .map(e -> new HistoryView(e.type(), e.direction(), e.otherId(),
                        names.getOrDefault(e.otherId(), "Akun dihapus"), e.at(), e.durationMinutes()))
                .toList();
    }
}
