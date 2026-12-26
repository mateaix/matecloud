package vip.mate.agent.domain.model.aggregate;

import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.AgentKind;
import vip.mate.agent.types.enums.AgentRoleType;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.ResourceShareScope;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Expert or Team host profile aggregate.
 *
 * <p>Follows the Team-as-Agent constraint: a {@link AgentKind#TEAM} host is a
 * coordinator only — it MUST have at least 2 distinct non-self members and MUST
 * NOT carry direct execution tools (shell/file-write/git/deploy).</p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class AgentProfileAggregate extends BaseEntity {

    public static final Set<String> FORBIDDEN_TEAM_HOST_TOOLS = Set.of(
            "shell_exec", "file_write", "git_commit", "deploy_release", "gateway_gray_apply",
            "gateway_ratelimit_apply", "gateway_timeout_apply",
            "workspace_write_file", "workspace_exec_test"
    );

    public static final List<String> DEFAULT_TEAM_HOST_TOOLS = List.of(
            "agent_list", "ask_agent_async", "memory_search", "send_file_to_user"
    );

    private String tenantId;
    private String code;
    private String name;
    private String nameEn;
    private AgentKind kind;
    private AgentRoleType roleType;
    private String description;
    private String icon;
    private String modelCode;
    private String systemPrompt;
    private HitlPolicy hitlPolicy;
    private ToolRiskLevel riskCeiling;
    private String toolAllowlistJson;
    private String memberIdsJson;

    @Setter(AccessLevel.NONE)
    private Integer enabled;
    @Setter(AccessLevel.NONE)
    private Integer builtIn;

    private Integer sort;
    private String mbtiType;
    private ResourceShareScope shareScope;
    private String forkedFromId;
    private Integer forkCount;

    public static AgentProfileAggregate create(String tenantId, String code, String name,
                                               AgentKind kind, AgentRoleType roleType,
                                               HitlPolicy hitlPolicy, ToolRiskLevel riskCeiling) {
        AgentProfileAggregate profile = AgentProfileAggregate.builder()
                .tenantId(tenantId)
                .code(code)
                .name(name)
                .kind(kind == null ? AgentKind.EXPERT : kind)
                .roleType(roleType == null ? AgentRoleType.GENERAL : roleType)
                .hitlPolicy(hitlPolicy == null ? HitlPolicy.PLAN_FIRST : hitlPolicy)
                .riskCeiling(riskCeiling == null ? ToolRiskLevel.L2 : riskCeiling)
                .toolAllowlistJson("[]")
                .memberIdsJson("[]")
                .enabled(1)
                .builtIn(0)
                .sort(0)
                .shareScope(ResourceShareScope.TENANT)
                .forkCount(0)
                .build();
        return profile;
    }

    public boolean isTeam() {
        return kind == AgentKind.TEAM;
    }

    public boolean isBuiltIn() {
        return builtIn != null && builtIn == 1;
    }

    public boolean isEnabled() {
        return enabled != null && enabled == 1;
    }

    public void enable() {
        this.enabled = 1;
    }

    public void disable() {
        this.enabled = 0;
    }

    public void markBuiltIn() {
        this.builtIn = 1;
    }

    public void incrementForkCount() {
        this.forkCount = (this.forkCount == null ? 0 : this.forkCount) + 1;
    }

    /**
     * Enforce coordinator-only invariants when {@code kind == TEAM}.
     */
    public void validateTeamConstraints(List<String> memberCodes, List<String> allowedTools) {
        if (!isTeam()) {
            return;
        }
        Set<String> distinct = new LinkedHashSet<>();
        if (memberCodes != null) {
            for (String m : memberCodes) {
                if (m != null && !m.isBlank()) {
                    distinct.add(m.trim());
                }
            }
        }
        if (code != null && distinct.contains(code)) {
            throw new BizException(AgentErrorCode.TEAM_CONSTRAINT_VIOLATION.getCode(),
                    "Team cannot include itself as a member: " + code);
        }
        if (distinct.size() < 2) {
            throw new BizException(AgentErrorCode.TEAM_CONSTRAINT_VIOLATION.getCode(),
                    "Team host requires at least 2 distinct members");
        }
        List<String> tools = allowedTools == null ? Collections.emptyList() : allowedTools;
        for (String tool : tools) {
            if (tool != null && FORBIDDEN_TEAM_HOST_TOOLS.contains(tool.trim())) {
                throw new BizException(AgentErrorCode.TEAM_CONSTRAINT_VIOLATION.getCode(),
                        "Team host must not attach execution tool: " + tool);
            }
        }
    }

    public void applyUpdate(String name, String nameEn, AgentRoleType roleType, String description,
                            String icon, String modelCode, String systemPrompt, HitlPolicy hitlPolicy,
                            ToolRiskLevel riskCeiling, String toolAllowlistJson,
                            String memberIdsJson, Integer sort) {
        if (name != null && !name.isBlank()) this.name = name;
        if (nameEn != null) this.nameEn = nameEn;
        if (roleType != null) this.roleType = roleType;
        if (description != null) this.description = description;
        if (icon != null && !icon.isBlank()) this.icon = icon;
        if (modelCode != null) this.modelCode = modelCode;
        if (systemPrompt != null) this.systemPrompt = systemPrompt;
        if (hitlPolicy != null) this.hitlPolicy = hitlPolicy;
        if (riskCeiling != null) this.riskCeiling = riskCeiling;
        if (toolAllowlistJson != null) this.toolAllowlistJson = toolAllowlistJson;
        if (memberIdsJson != null) this.memberIdsJson = memberIdsJson;
        if (sort != null) this.sort = sort;
    }
}
