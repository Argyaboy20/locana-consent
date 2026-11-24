package com.locana.repository;

import com.locana.entity.ConsentRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ConsentRequestRepository extends JpaRepository<ConsentRequest, UUID> {
    List<ConsentRequest> findByTargetIdAndStatus(UUID targetId, ConsentRequest.Status status);
    List<ConsentRequest> findByRequesterIdAndStatus(UUID requesterId, ConsentRequest.Status status);
    List<ConsentRequest> findByRequesterIdOrTargetId(UUID requesterId, UUID targetId);
    void deleteByRequesterId(UUID requesterId);
    void deleteByTargetId(UUID targetId);
}
