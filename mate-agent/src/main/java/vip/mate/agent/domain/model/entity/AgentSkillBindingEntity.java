package vip.mate.agent.domain.model.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.base.model.entity.BaseEntity;

@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class AgentSkillBindingEntity extends BaseEntity {
    private String tenantId;
    private String agentCode;
    private String skillCode;
    private Integer enabled;
}
