package com.locana.dto;

import java.util.UUID;

public class ConsentRespondDto {
    private UUID requestId;
    private boolean approve;
    // null = berlaku sampai dicabut; selain itu dalam menit (60, 480, 1440, dst)
    private Integer durationMinutes;

    public UUID getRequestId() { return requestId; }
    public void setRequestId(UUID requestId) { this.requestId = requestId; }
    public boolean isApprove() { return approve; }
    public void setApprove(boolean approve) { this.approve = approve; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }
}
