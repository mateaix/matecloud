package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.aggregate.DeployReleaseAggregate;
import vip.mate.agent.domain.model.valobj.SloEvaluationResult;
import vip.mate.agent.domain.model.valobj.SloMetricsSnapshot;
import vip.mate.agent.domain.service.SloRollbackPolicyService;
import vip.mate.agent.types.enums.ReleaseStatus;
import vip.mate.base.exception.BizException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeployReleaseDomainTest {

    private final SloRollbackPolicyService sloPolicy = new SloRollbackPolicyService();

    @Test
    void enforcesIdentifiersWeightsAndStateTransitions() {
        assertThatThrownBy(() -> DeployReleaseAggregate.create(
                "r-1", "0", null, "mate\"system", "v2", "v1", 10, 0.02, 500, 60))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> DeployReleaseAggregate.create(
                "r-1", "0", null, "mate-system", "v2", "v1", 0, 0.02, 500, 60))
                .isInstanceOf(BizException.class);

        DeployReleaseAggregate release = DeployReleaseAggregate.create(
                "r-1", "0", null, "mate-system", "v2", "v1", 10, 0.02, 500, 60);
        release.recordPreflight(true, "PASS all");
        release.attachApproval("a-1");
        assertThat(release.getStatus()).isEqualTo(ReleaseStatus.WAITING_APPROVAL);

        release.startCanaryObservation("{\"mode\":\"OFF\"}", "{\"mode\":\"WEIGHTED\"}");
        assertThat(release.getStatus()).isEqualTo(ReleaseStatus.CANARY_OBSERVING);

        release.promote();
        assertThat(release.getStatus()).isEqualTo(ReleaseStatus.PROMOTED);
        assertThat(release.getCanaryWeight()).isEqualTo(100);
        assertThatThrownBy(() -> release.markRolledBack("too late"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void sloPolicyDetectsErrorRateLatencyAndHealthBreaches() {
        DeployReleaseAggregate release = DeployReleaseAggregate.create(
                "r-2", "0", null, "mate-system", "v2", "v1", 10, 0.02, 500.0, 60);

        SloEvaluationResult healthy = sloPolicy.evaluate(release,
                new SloMetricsSnapshot("mate-system", "5m", true, 0.005, 180.0, 100.0, "test"));
        assertThat(healthy.breached()).isFalse();

        SloEvaluationResult errBreach = sloPolicy.evaluate(release,
                new SloMetricsSnapshot("mate-system", "5m", true, 0.08, 180.0, 100.0, "test"));
        assertThat(errBreach.breached()).isTrue();
        assertThat(errBreach.reason()).contains("Error rate");

        SloEvaluationResult latBreach = sloPolicy.evaluate(release,
                new SloMetricsSnapshot("mate-system", "5m", true, 0.005, 920.0, 100.0, "test"));
        assertThat(latBreach.breached()).isTrue();
        assertThat(latBreach.reason()).contains("P99");

        SloEvaluationResult down = sloPolicy.evaluate(release,
                new SloMetricsSnapshot("mate-system", "5m", false, 0.0, 0.0, 0.0, "test"));
        assertThat(down.breached()).isTrue();
    }
}
