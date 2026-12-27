package vip.mate.agent.domain.model.aggregate;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.MemoryTier;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

import java.time.LocalDateTime;

@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class AgentMemoryAggregate extends BaseEntity {
    private String tenantId;
    private String agentCode;
    private String workspaceId;
    private MemoryTier tier;
    private String title;
    private String content;
    private String tags;
    private Integer importance;
    private Integer recallCount;
    private LocalDateTime lastRecalledAt;
    private Integer pinned;

    public static AgentMemoryAggregate create(String id, String tenantId, String agentCode,
                                              String workspaceId, MemoryTier tier,
                                              String title, String content, String tags,
                                              Integer importance) {
        if (title == null || title.isBlank() || content == null || content.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "title and content are required");
        }
        int imp = importance == null ? 5 : importance;
        if (imp < 1 || imp > 10) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "importance must be in [1, 10]");
        }
        return AgentMemoryAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .agentCode(agentCode == null || agentCode.isBlank() ? "*" : agentCode.trim())
                .workspaceId(workspaceId)
                .tier(tier == null ? MemoryTier.SEMANTIC : tier)
                .title(title.trim())
                .content(content.trim())
                .tags(tags == null ? "" : tags.trim())
                .importance(imp)
                .recallCount(0)
                .pinned(0)
                .build();
    }

    public void recordRecall() {
        this.recallCount = (this.recallCount == null ? 0 : this.recallCount) + 1;
        this.lastRecalledAt = LocalDateTime.now();
    }

    public void update(MemoryTier tier, String title, String content, String tags, Integer importance) {
        if (title != null && title.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "title cannot be blank");
        }
        if (content != null && content.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "content cannot be blank");
        }
        if (importance != null && (importance < 1 || importance > 10)) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "importance must be in [1, 10]");
        }
        if (tier != null) this.tier = tier;
        if (title != null) this.title = title.trim();
        if (content != null) this.content = content.trim();
        if (tags != null) this.tags = tags.trim();
        if (importance != null) this.importance = importance;
    }

    public void pin(boolean value) {
        this.pinned = value ? 1 : 0;
    }

    public boolean isPinned() {
        return pinned != null && pinned == 1;
    }
}
