package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.ProjectStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentProjectAggregate {
    private String id;
    private String tenantId;
    private String projectCode;
    private String name;
    private String description;
    private String repoUrl;
    private String defaultBranch;
    private String defaultAgentCode;
    private ProjectStatus status;
    private String ownerId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static AgentProjectAggregate create(String id, String tenantId, String projectCode, String name,
                                               String description, String repoUrl, String defaultBranch,
                                               String defaultAgentCode, String ownerId) {
        if (projectCode == null || !projectCode.matches("^[a-z0-9][a-z0-9_-]{1,62}$")) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "projectCode must match ^[a-z0-9][a-z0-9_-]{1,62}$");
        }
        if (name == null || name.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Project name is required");
        }
        return AgentProjectAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .projectCode(projectCode)
                .name(name.trim())
                .description(description == null ? "" : description.trim())
                .repoUrl(repoUrl == null ? "" : repoUrl.trim())
                .defaultBranch(defaultBranch == null || defaultBranch.isBlank() ? "main" : defaultBranch.trim())
                .defaultAgentCode(defaultAgentCode == null || defaultAgentCode.isBlank()
                        ? "dev-delivery-team" : defaultAgentCode.trim())
                .status(ProjectStatus.ACTIVE)
                .ownerId(ownerId == null || ownerId.isBlank() ? "system" : ownerId)
                .build();
    }

    public void archive() {
        this.status = ProjectStatus.ARCHIVED;
    }

    public void activate() {
        this.status = ProjectStatus.ACTIVE;
    }

    public void updateMetadata(String name, String description, String repoUrl,
                               String defaultBranch, String defaultAgentCode) {
        if (name != null && !name.isBlank()) this.name = name.trim();
        if (description != null) this.description = description.trim();
        if (repoUrl != null) this.repoUrl = repoUrl.trim();
        if (defaultBranch != null && !defaultBranch.isBlank()) this.defaultBranch = defaultBranch.trim();
        if (defaultAgentCode != null && !defaultAgentCode.isBlank()) this.defaultAgentCode = defaultAgentCode.trim();
    }
}
