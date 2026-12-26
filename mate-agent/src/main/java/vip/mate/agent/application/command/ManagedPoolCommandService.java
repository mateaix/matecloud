package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IManagedPoolRepository;
import vip.mate.agent.domain.model.aggregate.ManagedAgentPoolAggregate;
import vip.mate.agent.domain.service.AutoScalingPolicyDomainService;
import vip.mate.agent.domain.service.AutoScalingPolicyDomainService.ScaleDecision;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.HealthStatus;
import vip.mate.agent.types.enums.PoolStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ManagedPoolCommandService {

    private final IManagedPoolRepository repository;
    private final AutoScalingPolicyDomainService scalingPolicy;

    public record CreatePoolCommand(String poolCode, String agentCode, int minReplicas, int maxReplicas, int targetQueueDepth) {}

    public List<ManagedAgentPoolAggregate> list() {
        return repository.findVisible(AgentAuthContext.currentTenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public ManagedAgentPoolAggregate create(CreatePoolCommand cmd) {
        if (cmd.poolCode() == null || !cmd.poolCode().matches("^[a-z0-9][a-z0-9_-]{1,62}$")) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Invalid poolCode");
        }
        int min = Math.max(0, cmd.minReplicas());
        int max = Math.max(min, Math.min(cmd.maxReplicas(), 100));
        ManagedAgentPoolAggregate agg = ManagedAgentPoolAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(AgentAuthContext.currentTenantId())
                .poolCode(cmd.poolCode())
                .agentCode(cmd.agentCode() == null || cmd.agentCode().isBlank() ? "dev-coder" : cmd.agentCode())
                .minReplicas(min)
                .maxReplicas(max)
                .currentReplicas(Math.max(1, min))
                .targetQueueDepth(Math.max(1, cmd.targetQueueDepth()))
                .status(PoolStatus.RUNNING)
                .healthStatus(HealthStatus.HEALTHY)
                .build();
        repository.save(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public ScaleDecision evaluateScale(String id, int queueDepth, int cooldownSeconds) {
        ManagedAgentPoolAggregate agg = mustOwn(id);
        LocalDateTime now = LocalDateTime.now();
        ScaleDecision decision = scalingPolicy.evaluate(agg, queueDepth, cooldownSeconds, now);
        if (decision.changed()) {
            agg.applyReplicas(decision.desiredReplicas(), now);
            repository.update(agg);
        }
        return decision;
    }

    @Transactional(rollbackFor = Exception.class)
    public ManagedAgentPoolAggregate setStatus(String id, PoolStatus target) {
        ManagedAgentPoolAggregate agg = mustOwn(id);
        switch (target) {
            case PAUSED -> agg.pause();
            case RUNNING -> agg.resume();
            case DRAINING -> agg.drain();
        }
        repository.update(agg);
        return agg;
    }

    private ManagedAgentPoolAggregate mustOwn(String id) {
        ManagedAgentPoolAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Pool not found"));
        if (!AgentAuthContext.currentTenantId().equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }
}
