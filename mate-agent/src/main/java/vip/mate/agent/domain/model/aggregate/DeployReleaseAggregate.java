package vip.mate.agent.domain.model.aggregate;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.ReleaseStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

/**
 * Canary deployment release aggregate enforcing valid service/version labels,
 * SLO thresholds, and deterministic promote/rollback lifecycle transitions.
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class DeployReleaseAggregate extends BaseEntity {

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[a-zA-Z0-9._-]+$");

    private String tenantId;
    private String taskId;
    private String approvalId;
    private String serviceName;
    private String targetVersion;
    private String stableVersion;
    private Integer canaryWeight;
    private ReleaseStatus status;
    private String preflightSummary;
    private String previousRuleJson;
    private String appliedRuleJson;
    private Double sloErrorRateMax;
    private Double sloP99MsMax;
    private Integer observationWindowSec;
    private Double observedErrorRate;
    private Double observedP99Ms;
    private Double observedQps;
    private String rollbackReason;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;

    public static DeployReleaseAggregate create(String id, String tenantId, String taskId,
                                                String serviceName, String targetVersion,
                                                String stableVersion, int canaryWeight,
                                                double sloErrorRateMax, double sloP99MsMax,
                                                int observationWindowSec) {
        validateIdentifier("serviceName", serviceName);
        validateIdentifier("targetVersion", targetVersion);
        String resolvedStable = (stableVersion == null || stableVersion.isBlank()) ? "stable" : stableVersion.trim();
        validateIdentifier("stableVersion", resolvedStable);
        if (canaryWeight < 1 || canaryWeight > 100) {
            throw invalidArg("canaryWeight must be between 1 and 100");
        }
        if (sloErrorRateMax <= 0.0 || sloErrorRateMax > 1.0) {
            throw invalidArg("sloErrorRateMax must be in (0, 1]");
        }
        if (sloP99MsMax <= 0.0) {
            throw invalidArg("sloP99MsMax must be positive");
        }
        if (observationWindowSec < 10) {
            throw invalidArg("observationWindowSec must be at least 10 seconds");
        }
        return DeployReleaseAggregate.builder()
                .id(id)
                .tenantId(tenantId)
                .taskId(taskId)
                .serviceName(serviceName.trim())
                .targetVersion(targetVersion.trim())
                .stableVersion(resolvedStable)
                .canaryWeight(canaryWeight)
                .status(ReleaseStatus.PREFLIGHT)
                .sloErrorRateMax(sloErrorRateMax)
                .sloP99MsMax(sloP99MsMax)
                .observationWindowSec(observationWindowSec)
                .startedAt(LocalDateTime.now())
                .build();
    }

    public void recordPreflight(boolean passed, String summary) {
        this.preflightSummary = summary;
        if (!passed) {
            this.status = ReleaseStatus.FAILED;
            this.rollbackReason = summary;
            this.finishedAt = LocalDateTime.now();
        }
    }

    public void attachApproval(String approvalId) {
        if (this.status == ReleaseStatus.FAILED || this.status == ReleaseStatus.ROLLED_BACK
                || this.status == ReleaseStatus.PROMOTED) {
            throw invalidState("attachApproval");
        }
        this.approvalId = approvalId;
        this.status = ReleaseStatus.WAITING_APPROVAL;
    }

    public void startCanaryObservation(String previousRuleJson, String appliedRuleJson) {
        if (this.status != ReleaseStatus.PREFLIGHT && this.status != ReleaseStatus.WAITING_APPROVAL) {
            throw invalidState("startCanaryObservation");
        }
        if (previousRuleJson != null && !previousRuleJson.isBlank()) {
            this.previousRuleJson = previousRuleJson;
        }
        this.appliedRuleJson = appliedRuleJson;
        this.status = ReleaseStatus.CANARY_OBSERVING;
    }

    public void recordObservation(double errorRate, double p99Ms, double qps) {
        this.observedErrorRate = errorRate;
        this.observedP99Ms = p99Ms;
        this.observedQps = qps;
    }

    public void promote() {
        if (this.status != ReleaseStatus.CANARY_OBSERVING) {
            throw invalidState("promote");
        }
        this.canaryWeight = 100;
        this.status = ReleaseStatus.PROMOTED;
        this.finishedAt = LocalDateTime.now();
    }

    public void markRolledBack(String reason) {
        if (this.status == ReleaseStatus.PROMOTED || this.status == ReleaseStatus.ROLLED_BACK) {
            throw invalidState("markRolledBack");
        }
        this.status = ReleaseStatus.ROLLED_BACK;
        this.rollbackReason = reason;
        this.finishedAt = LocalDateTime.now();
    }

    public static void validateIdentifier(String field, String value) {
        if (value == null || value.isBlank() || !SAFE_IDENTIFIER.matcher(value.trim()).matches()) {
            throw invalidArg("Invalid " + field + ": " + value);
        }
    }

    private BizException invalidState(String action) {
        return new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                "Cannot " + action + " when release status is " + status);
    }

    private static BizException invalidArg(String msg) {
        return new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), msg);
    }
}
