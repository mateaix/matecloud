package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.aggregate.DeployReleaseAggregate;
import vip.mate.agent.domain.model.valobj.SloEvaluationResult;
import vip.mate.agent.domain.model.valobj.SloMetricsSnapshot;

import java.util.Locale;

/**
 * Pure Java SLO gate evaluator determining whether an active canary release
 * must automatically roll back to its previous gateway routing baseline.
 */
public class SloRollbackPolicyService {

    public SloEvaluationResult evaluate(DeployReleaseAggregate release, SloMetricsSnapshot snapshot) {
        if (snapshot == null || !snapshot.healthy()) {
            return new SloEvaluationResult(true, "Target service health probe reported unhealthy");
        }
        double maxErr = release.getSloErrorRateMax() == null ? 0.02 : release.getSloErrorRateMax();
        if (snapshot.errorRate() > maxErr) {
            return new SloEvaluationResult(true,
                    String.format(Locale.ROOT, "Error rate %.2f%% exceeded SLO threshold %.2f%%",
                            snapshot.errorRate() * 100.0, maxErr * 100.0));
        }
        double maxP99 = release.getSloP99MsMax() == null ? 500.0 : release.getSloP99MsMax();
        if (snapshot.p99Ms() > maxP99) {
            return new SloEvaluationResult(true,
                    String.format(Locale.ROOT, "P99 latency %.1fms exceeded SLO threshold %.1fms",
                            snapshot.p99Ms(), maxP99));
        }
        return new SloEvaluationResult(false, "SLO healthy");
    }
}
