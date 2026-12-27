package vip.mate.agent.domain.model.aggregate;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.ResourceShareScope;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

import java.util.regex.Pattern;

@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class SkillPackageAggregate extends BaseEntity {
    private static final Pattern SAFE_CODE = Pattern.compile("^[a-z0-9._-]+$");

    private String tenantId;
    private String code;
    private String name;
    private String version;
    private String category;
    private String description;
    private String promptTemplate;
    private String toolBindingsJson;
    private ResourceShareScope shareScope;
    private Integer installCount;
    private Integer enabled;
    private Integer builtIn;

    public static SkillPackageAggregate create(String id, String tenantId, String code, String name,
                                               String version, String category, String description,
                                               String promptTemplate, String toolBindingsJson,
                                               ResourceShareScope shareScope) {
        if (code == null || !SAFE_CODE.matcher(code.trim()).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Invalid skill code (must match ^[a-z0-9._-]+$): " + code);
        }
        if (name == null || name.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Skill name is required");
        }
        return SkillPackageAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .code(code.trim())
                .name(name.trim())
                .version(version == null || version.isBlank() ? "1.0.0" : version.trim())
                .category(category == null || category.isBlank() ? "engineering" : category.trim())
                .description(description)
                .promptTemplate(promptTemplate)
                .toolBindingsJson(toolBindingsJson == null || toolBindingsJson.isBlank() ? "[]" : toolBindingsJson)
                .shareScope(shareScope == null ? ResourceShareScope.TENANT : shareScope)
                .installCount(0)
                .enabled(1)
                .builtIn(0)
                .build();
    }

    public boolean isBuiltIn() {
        return builtIn != null && builtIn == 1;
    }

    public void update(String name, String version, String category, String description,
                       String promptTemplate, String toolBindingsJson, ResourceShareScope shareScope) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
        if (version != null && !version.isBlank()) {
            this.version = version.trim();
        }
        if (category != null && !category.isBlank()) {
            this.category = category.trim();
        }
        if (description != null) {
            this.description = description.trim();
        }
        if (promptTemplate != null) {
            this.promptTemplate = promptTemplate;
        }
        if (toolBindingsJson != null && !toolBindingsJson.isBlank()) {
            this.toolBindingsJson = toolBindingsJson;
        }
        if (shareScope != null) {
            this.shareScope = shareScope;
        }
    }

    public void toggleEnabled(boolean enable) {
        this.enabled = enable ? 1 : 0;
    }

    public void incrementInstall() {
        this.installCount = (this.installCount == null ? 0 : this.installCount) + 1;
    }
}
