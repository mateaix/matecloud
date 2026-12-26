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
public class KnowledgeDocEntity extends BaseEntity {
    private String tenantId;
    private String title;
    private String category;
    private String tags;
    private String content;
    private String sourceRef;
    private Integer enabled;

    public boolean isEnabled() {
        return enabled == null || enabled == 1;
    }
}
