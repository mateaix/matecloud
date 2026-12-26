package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.aggregate.ManagedAgentPoolAggregate;
import vip.mate.agent.domain.service.AutoScalingPolicyDomainService;
import vip.mate.agent.types.enums.PoolStatus;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoScalingPolicyDomainServiceTest {

    private final AutoScalingPolicyDomainService policy = new AutoScalingPolicyDomainService();

    @Test
    void clampsReplicasRespectsCooldownAndFreezesWhenPaused() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 26, 12, 0);
        ManagedAgentPoolAggregate pool = ManagedAgentPoolAggregate.builder()
                .minReplicas(1).maxReplicas(5).currentReplicas(2).targetQueueDepth(3)
                .status(PoolStatus.RUNNING).build();

        var up = policy.evaluate(pool, 30, 60, now);
        assertTrue(up.changed());
        assertEquals(5, up.desiredReplicas());

        pool.applyReplicas(5, now);
        var cooldown = policy.evaluate(pool, 0, 60, now.plusSeconds(20));
        assertFalse(cooldown.changed());

        var down = policy.evaluate(pool, 0, 60, now.plusSeconds(120));
        assertTrue(down.changed());
        assertEquals(1, down.desiredReplicas());

        pool.pause();
        var frozen = policy.evaluate(pool, 20, 0, now.plusSeconds(200));
        assertFalse(frozen.changed());
    }
}
