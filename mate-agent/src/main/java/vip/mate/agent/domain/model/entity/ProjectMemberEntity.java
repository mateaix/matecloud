package vip.mate.agent.domain.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.ProjectMemberType;
import vip.mate.agent.types.enums.ProjectRole;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectMemberEntity {
    private String id;
    private String projectId;
    private ProjectMemberType memberType;
    private String memberRef;
    private ProjectRole role;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
