package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.aggregate.ManagedAgentPoolAggregate;
import vip.mate.agent.types.enums.PoolStatus;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Pure Java autoscaling policy evaluator for managed agent instance pools.
 */
public class AutoScalingPolicyDomainService {

    public record ScaleDecision(int previousReplicas, int desiredReplicas, boolean changed, String reason) {}

    public ScaleDecision evaluate(ManagedAgentPoolAggregate pool, int queueDepth, int cooldownSeconds, LocalDateTime now) {
        int current = pool.getCurrentReplicas() == null ? 1 : pool.getCurrentReplicas();
        if (pool.getStatus() != PoolStatus.RUNNING) {
            return new ScaleDecision(current, current, false, "Pool is " + pool.getStatus() + ", scaling frozen");
        }
        if (pool.getLastScaledAt() != null && cooldownSeconds > 0
                && Duration.between(pool.getLastScaledAt(), now).getSeconds() < cooldownSeconds) {
            return new ScaleDecision(current, current, false, "In cooldown window");
        }
        int min = Math.max(0, pool.getMinReplicas() == null ? 1 : pool.getMinReplicas());
        int max = Math.max(min, pool.getMaxReplicas() == null ? 10 : pool.getMaxReplicas());
        int target = Math.max(1, pool.getTargetQueueDepth() == null ? 3 : pool.getTargetQueueDepth());

        int rawDesired = queueDepth <= 0 ? min : (int) Math.ceil((double) queueDepth / target);
        int clamped = Math.max(min, Math.min(max, rawDesired));
        boolean changed = clamped != current;
        String reason = changed
                ? "queueDepth=" + queueDepth + ", target=" + target + " -> " + current + " to " + clamped
                : "Already at desired replicas=" + current;
        return new ScaleDecision(current, clamped, changed, reason);
    }
}
