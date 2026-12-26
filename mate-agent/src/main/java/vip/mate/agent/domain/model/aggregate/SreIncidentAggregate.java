package vip.mate.agent.domain.model.aggregate;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.IncidentStatus;
import vip.mate.base.model.entity.BaseEntity;

import java.time.LocalDateTime;

@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class SreIncidentAggregate extends BaseEntity {

    private String tenantId;
    private String fingerprint;
    private String alertName;
    private String severity;
    private String serviceName;
    private String summary;
    private String labelsJson;
    private IncidentStatus status;
    private String diagnosisTaskId;
    private String handoffTaskId;
    private String rootCauseSummary;
    private LocalDateTime firedAt;
    private LocalDateTime resolvedAt;

    public static SreIncidentAggregate createFromAlert(String id, String tenantId, String fingerprint,
                                                       String alertName, String severity,
                                                       String serviceName, String summary,
                                                       String labelsJson) {
        return SreIncidentAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .fingerprint(fingerprint)
                .alertName(alertName == null || alertName.isBlank() ? "UnknownAlert" : alertName.trim())
                .severity(severity == null || severity.isBlank() ? "warning" : severity.trim().toLowerCase())
                .serviceName(serviceName == null || serviceName.isBlank() ? "mate-system" : serviceName.trim())
                .summary(summary)
                .labelsJson(labelsJson == null || labelsJson.isBlank() ? "{}" : labelsJson)
                .status(IncidentStatus.DIAGNOSING)
                .firedAt(LocalDateTime.now())
                .build();
    }

    public void attachDiagnosis(String diagnosisTaskId, String rootCauseSummary) {
        this.diagnosisTaskId = diagnosisTaskId;
        this.rootCauseSummary = rootCauseSummary;
        if (this.status == IncidentStatus.DIAGNOSING) {
            this.status = IncidentStatus.DIAGNOSED;
        }
    }

    public void handoffToTeam(String handoffTaskId) {
        this.handoffTaskId = handoffTaskId;
        this.status = IncidentStatus.HANDED_OFF;
    }

    public void resolve() {
        this.status = IncidentStatus.RESOLVED;
        this.resolvedAt = LocalDateTime.now();
    }

    public boolean isCritical() {
        return "critical".equalsIgnoreCase(this.severity) || "p0".equalsIgnoreCase(this.severity);
    }
}
