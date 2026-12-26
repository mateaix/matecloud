package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.application.command.AgentMemoryCommandService.CreateMemoryCommand;
import vip.mate.agent.application.command.SkillPackageCommandService.CreateSkillCommand;
import vip.mate.agent.domain.adapter.repository.IAgentStepRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.ISkillDistillationRepository;
import vip.mate.agent.domain.model.aggregate.AgentMemoryAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.SkillDistillationAggregate;
import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.domain.service.SkillDistillationDomainService;
import vip.mate.agent.domain.service.SkillDistillationDomainService.DistilledBlueprint;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.DistillationStatus;
import vip.mate.agent.types.enums.MemoryTier;
import vip.mate.agent.types.enums.ResourceShareScope;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SkillDistillationCommandService {

    private final ISkillDistillationRepository repository;
    private final IAgentTaskRepository taskRepository;
    private final IAgentStepRepository stepRepository;
    private final SkillDistillationDomainService domainService;
    private final SkillPackageCommandService skillService;
    private final AgentMemoryCommandService memoryService;

    public List<SkillDistillationAggregate> list(DistillationStatus status) {
        return repository.findByTenant(AgentAuthContext.currentTenantId(), status);
    }

    @Transactional(rollbackFor = Exception.class)
    public SkillDistillationAggregate distillFromTask(String taskId) {
        AgentTaskAggregate task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BizException(AgentErrorCode.TASK_NOT_FOUND));
        String tenantId = AgentAuthContext.currentTenantId();
        if (task.getTenantId() != null && !task.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        DistilledBlueprint bp = domainService.distill(task, stepRepository.findByTaskId(taskId));
        SkillDistillationAggregate agg = SkillDistillationAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(tenantId)
                .sourceTaskId(taskId)
                .agentCode(task.getAgentCode())
                .status(DistillationStatus.CANDIDATE)
                .proposedSkillCode(bp.proposedSkillCode())
                .proposedTitle(bp.proposedTitle())
                .extractedPattern(bp.extractedPattern())
                .confidence(bp.confidence())
                .build();
        repository.save(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public SkillDistillationAggregate promote(String id) {
        SkillDistillationAggregate agg = mustOwn(id);
        if (agg.getStatus() != DistillationStatus.CANDIDATE) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Only CANDIDATE distillation can be promoted");
        }
        SkillPackageAggregate skill = skillService.createSkill(new CreateSkillCommand(
                agg.getProposedSkillCode(), agg.getProposedTitle(), "1.0.0", "distilled",
                "从任务 " + agg.getSourceTaskId() + " 自动提炼的可复用技能",
                agg.getExtractedPattern(), "[]", ResourceShareScope.TENANT));
        AgentMemoryAggregate memory = memoryService.create(new CreateMemoryCommand(
                agg.getAgentCode(), null, MemoryTier.PROCEDURAL, agg.getProposedTitle(),
                agg.getExtractedPattern(), "distilled,auto", 8));
        agg.markPromoted(skill.getId(), memory.getId());
        repository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public SkillDistillationAggregate dismiss(String id) {
        SkillDistillationAggregate agg = mustOwn(id);
        agg.dismiss();
        repository.update(agg);
        return agg;
    }

    private SkillDistillationAggregate mustOwn(String id) {
        SkillDistillationAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Distillation not found"));
        if (!AgentAuthContext.currentTenantId().equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }
}
