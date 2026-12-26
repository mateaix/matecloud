package vip.mate.agent.application.command;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.service.MbtiPersonaCatalogService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.AgentKind;
import vip.mate.agent.types.enums.AgentRoleType;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.ResourceShareScope;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AgentProfileCommandService {

    private final IAgentProfileRepository profileRepository;
    private final ObjectMapper objectMapper;
    private final MbtiPersonaCatalogService mbtiService = new MbtiPersonaCatalogService();

    public record ProfileSaveCommand(
            String code,
            String name,
            String nameEn,
            AgentKind kind,
            AgentRoleType roleType,
            String description,
            String icon,
            String modelCode,
            String systemPrompt,
            HitlPolicy hitlPolicy,
            ToolRiskLevel riskCeiling,
            List<String> toolAllowlist,
            List<String> memberCodes,
            Integer sort,
            String mbtiType,
            ResourceShareScope shareScope
    ) {}

    @Transactional(rollbackFor = Exception.class)
    public String create(ProfileSaveCommand cmd) {
        if (cmd.code() == null || cmd.code().isBlank() || cmd.name() == null || cmd.name().isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "code and name are required");
        }
        if (profileRepository.findByCode(cmd.code().trim()).isPresent()) {
            throw new BizException(AgentErrorCode.DUPLICATE_PROFILE_CODE);
        }
        AgentKind kind = cmd.kind() == null ? AgentKind.EXPERT : cmd.kind();
        List<String> tools = (kind == AgentKind.TEAM && (cmd.toolAllowlist() == null || cmd.toolAllowlist().isEmpty()))
                ? AgentProfileAggregate.DEFAULT_TEAM_HOST_TOOLS
                : (cmd.toolAllowlist() == null ? List.of() : cmd.toolAllowlist());
        List<String> members = cmd.memberCodes() == null ? List.of() : cmd.memberCodes();

        AgentProfileAggregate agg = AgentProfileAggregate.create(
                AgentAuthContext.currentTenantId(), cmd.code().trim(), cmd.name().trim(),
                kind, cmd.roleType(), cmd.hitlPolicy(), cmd.riskCeiling());
        agg.setId(SnowflakeUtil.newSnowflakeId());
        agg.applyUpdate(cmd.name().trim(), cmd.nameEn(), cmd.roleType(), cmd.description(),
                cmd.icon(), cmd.modelCode(), cmd.systemPrompt(), cmd.hitlPolicy(), cmd.riskCeiling(),
                writeJson(tools), writeJson(members), cmd.sort());
        if (cmd.mbtiType() != null && !cmd.mbtiType().isBlank()) {
            agg.setMbtiType(mbtiService.validateOrNull(cmd.mbtiType()).code());
        }
        if (cmd.shareScope() != null) {
            agg.setShareScope(cmd.shareScope());
        }
        validateTeam(agg, members, tools);
        profileRepository.save(agg);
        return agg.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(String id, ProfileSaveCommand cmd) {
        AgentProfileAggregate agg = profileRepository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        assertTenantEditable(agg);
        List<String> tools = cmd.toolAllowlist() != null ? cmd.toolAllowlist() : readJsonList(agg.getToolAllowlistJson());
        List<String> members = cmd.memberCodes() != null ? cmd.memberCodes() : readJsonList(agg.getMemberIdsJson());
        validateTeam(agg, members, tools);
        agg.applyUpdate(cmd.name(), cmd.nameEn(), cmd.roleType(), cmd.description(),
                cmd.icon(), cmd.modelCode(), cmd.systemPrompt(), cmd.hitlPolicy(), cmd.riskCeiling(),
                writeJson(tools), writeJson(members), cmd.sort());
        if (cmd.mbtiType() != null) {
            agg.setMbtiType(cmd.mbtiType().isBlank() ? null : mbtiService.validateOrNull(cmd.mbtiType()).code());
        }
        if (cmd.shareScope() != null) {
            agg.setShareScope(cmd.shareScope());
        }
        profileRepository.update(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public void toggleEnabled(String id, boolean enabled) {
        AgentProfileAggregate agg = profileRepository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        assertTenantEditable(agg);
        if (enabled) agg.enable(); else agg.disable();
        profileRepository.update(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        AgentProfileAggregate agg = profileRepository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        assertTenantEditable(agg);
        if (agg.isBuiltIn()) {
            throw new BizException(AgentErrorCode.CANNOT_DELETE_BUILTIN);
        }
        if (!agg.isTeam()) {
            List<AgentProfileAggregate> teams = profileRepository.findAll(AgentKind.TEAM, false);
            for (AgentProfileAggregate team : teams) {
                if (readJsonList(team.getMemberIdsJson()).contains(agg.getCode())) {
                    throw new BizException(AgentErrorCode.TEAM_CONSTRAINT_VIOLATION.getCode(),
                            "Cannot delete expert referenced by team: " + team.getCode());
                }
            }
        }
        profileRepository.deleteById(id);
    }

    public List<AgentProfileAggregate> listMarketplace() {
        String tenantId = AgentAuthContext.currentTenantId();
        return profileRepository.findAll(null, true).stream()
                .filter(p -> p.getShareScope() == ResourceShareScope.GLOBAL
                        || (p.getShareScope() == ResourceShareScope.TENANT && tenantId.equals(p.getTenantId())))
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public String forkProfile(String sourceId, String newCode, String newName) {
        AgentProfileAggregate source = profileRepository.findById(sourceId)
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        if (source.getShareScope() == ResourceShareScope.PRIVATE
                && !AgentAuthContext.currentTenantId().equals(source.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        String code = (newCode == null || newCode.isBlank())
                ? source.getCode() + "-fork-" + (System.currentTimeMillis() % 10000)
                : newCode.trim();
        if (profileRepository.findByCode(code).isPresent()) {
            throw new BizException(AgentErrorCode.DUPLICATE_PROFILE_CODE);
        }
        String name = (newName == null || newName.isBlank()) ? source.getName() + " (Fork)" : newName.trim();
        AgentProfileAggregate clone = AgentProfileAggregate.create(
                AgentAuthContext.currentTenantId(), code, name,
                source.getKind(), source.getRoleType(), source.getHitlPolicy(), source.getRiskCeiling());
        clone.setId(SnowflakeUtil.newSnowflakeId());
        clone.applyUpdate(name, source.getNameEn(), source.getRoleType(), source.getDescription(),
                source.getIcon(), source.getModelCode(), source.getSystemPrompt(),
                source.getHitlPolicy(), source.getRiskCeiling(),
                source.getToolAllowlistJson(), source.getMemberIdsJson(), source.getSort());
        clone.setMbtiType(source.getMbtiType());
        clone.setShareScope(ResourceShareScope.PRIVATE);
        clone.setForkedFromId(source.getId());
        profileRepository.save(clone);
        source.incrementForkCount();
        profileRepository.update(source);
        return clone.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateShareScope(String id, ResourceShareScope scope) {
        AgentProfileAggregate agg = profileRepository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        assertTenantEditable(agg);
        agg.setShareScope(scope == null ? ResourceShareScope.TENANT : scope);
        profileRepository.update(agg);
    }

    private void assertTenantEditable(AgentProfileAggregate agg) {
        String tenantId = AgentAuthContext.currentTenantId();
        if (agg.getTenantId() != null && !"0".equals(agg.getTenantId()) && !agg.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.PROFILE_NOT_FOUND);
        }
    }

    private void validateTeam(AgentProfileAggregate agg, List<String> members, List<String> tools) {
        if (!agg.isTeam()) {
            return;
        }
        agg.validateTeamConstraints(members, tools);
        // Reject nested teams: every member code must refer to an existing EXPERT.
        for (String memberCode : members) {
            AgentProfileAggregate member = profileRepository.findByCode(memberCode)
                    .orElseThrow(() -> new BizException(AgentErrorCode.TEAM_CONSTRAINT_VIOLATION.getCode(),
                            "Unknown team member: " + memberCode));
            if (member.isTeam()) {
                throw new BizException(AgentErrorCode.TEAM_CONSTRAINT_VIOLATION.getCode(),
                        "Nested teams are not allowed: " + memberCode);
            }
        }
    }

    private String writeJson(List<String> list) {
        try {
            return objectMapper.writeValueAsString(list == null ? List.of() : list);
        } catch (Exception e) {
            return "[]";
        }
    }

    private List<String> readJsonList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
