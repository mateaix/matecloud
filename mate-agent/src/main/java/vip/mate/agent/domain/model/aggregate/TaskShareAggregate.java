package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Pure domain aggregate representing a read-only shareable snapshot link for an agent session.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskShareAggregate {

    private String id;
    private String tenantId;
    private String taskId;
    private String shareToken;
    private String title;
    private String createdBy;
    private LocalDateTime expiresAt;
    private Integer revoked;
    private Long viewCount;
    private LocalDateTime createdAt;

    public static TaskShareAggregate create(String id, String tenantId, String taskId,
                                            String shareToken, String title, String createdBy,
                                            Integer expireHours) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime exp = null;
        if (expireHours == null) {
            exp = now.plusHours(168);
        } else if (expireHours > 0) {
            exp = now.plusHours(Math.min(expireHours, 24 * 365));
        }
        return TaskShareAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .taskId(taskId)
                .shareToken(shareToken)
                .title(title == null || title.isBlank() ? "共享对话" : title.trim())
                .createdBy(createdBy)
                .expiresAt(exp)
                .revoked(0)
                .viewCount(0L)
                .createdAt(now)
                .build();
    }

    public boolean isRevoked() {
        return revoked != null && revoked == 1;
    }

    public boolean isExpired(LocalDateTime now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    public void revoke() {
        this.revoked = 1;
    }

    public void incrementViews() {
        this.viewCount = (this.viewCount == null ? 0L : this.viewCount) + 1L;
    }
}
