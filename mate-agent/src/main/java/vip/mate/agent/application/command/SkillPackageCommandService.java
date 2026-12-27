package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IAgentSkillBindingRepository;
import vip.mate.agent.domain.adapter.repository.ISkillPackageRepository;
import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.domain.model.entity.AgentSkillBindingEntity;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.ResourceShareScope;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SkillPackageCommandService {

    private final ISkillPackageRepository skillRepository;
    private final IAgentSkillBindingRepository bindingRepository;

    public record CreateSkillCommand(String code, String name, String version, String category,
                                     String description, String promptTemplate,
                                     String toolBindingsJson, ResourceShareScope shareScope) {}

    public record UpdateSkillCommand(String name, String version, String category,
                                     String description, String promptTemplate,
                                     String toolBindingsJson, ResourceShareScope shareScope) {}

    public List<SkillPackageAggregate> listSkills(String category, ResourceShareScope scope) {
        return skillRepository.findVisible(AgentAuthContext.currentTenantId(), category, scope);
    }

    @Transactional(rollbackFor = Exception.class)
    public SkillPackageAggregate createSkill(CreateSkillCommand cmd) {
        if (cmd.code() != null && skillRepository.findByCode(cmd.code().trim()).isPresent()) {
            throw new BizException(AgentErrorCode.DUPLICATE_PROFILE_CODE.getCode(),
                    "Skill code already exists: " + cmd.code());
        }
        SkillPackageAggregate agg = SkillPackageAggregate.create(
                SnowflakeUtil.newSnowflakeId(), AgentAuthContext.currentTenantId(),
                cmd.code(), cmd.name(), cmd.version(), cmd.category(),
                cmd.description(), cmd.promptTemplate(), cmd.toolBindingsJson(), cmd.shareScope());
        skillRepository.save(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public SkillPackageAggregate updateSkill(String id, UpdateSkillCommand cmd) {
        SkillPackageAggregate agg = mustOwnMutable(id);
        agg.update(cmd.name(), cmd.version(), cmd.category(), cmd.description(),
                cmd.promptTemplate(), cmd.toolBindingsJson(), cmd.shareScope());
        skillRepository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public SkillPackageAggregate toggleEnabled(String id, boolean enabled) {
        SkillPackageAggregate agg = mustOwnMutable(id);
        agg.toggleEnabled(enabled);
        skillRepository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteSkill(String id) {
        mustOwnMutable(id);
        skillRepository.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentSkillBindingEntity bindSkill(String agentCode, String skillCode) {
        String tenantId = AgentAuthContext.currentTenantId();
        SkillPackageAggregate skill = skillRepository.findByCode(skillCode)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                        "Skill not found: " + skillCode));
        var existing = bindingRepository.findBinding(tenantId, agentCode, skillCode);
        if (existing.isPresent()) {
            return existing.get();
        }
        AgentSkillBindingEntity binding = AgentSkillBindingEntity.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(tenantId)
                .agentCode(agentCode)
                .skillCode(skillCode)
                .enabled(1)
                .build();
        bindingRepository.save(binding);
        skill.incrementInstall();
        skillRepository.update(skill);
        return binding;
    }

    @Transactional(rollbackFor = Exception.class)
    public void unbindSkill(String agentCode, String skillCode) {
        bindingRepository.findBinding(AgentAuthContext.currentTenantId(), agentCode, skillCode)
                .ifPresent(b -> bindingRepository.deleteById(b.getId()));
    }

    public List<AgentSkillBindingEntity> listAgentSkills(String agentCode) {
        return bindingRepository.findByAgent(AgentAuthContext.currentTenantId(), agentCode);
    }

    private SkillPackageAggregate mustOwnMutable(String id) {
        SkillPackageAggregate agg = skillRepository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Skill not found"));
        if (agg.isBuiltIn()) {
            throw new BizException(AgentErrorCode.CANNOT_DELETE_BUILTIN.getCode(), "Cannot modify built-in skill");
        }
        String tenantId = AgentAuthContext.currentTenantId();
        if (agg.getTenantId() != null && !"0".equals(agg.getTenantId()) && !agg.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }
}
