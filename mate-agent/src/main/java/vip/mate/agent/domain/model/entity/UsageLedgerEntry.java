package vip.mate.agent.domain.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UsageLedgerEntry {
    private String id;
    private String tenantId;
    private String taskId;
    private String agentCode;
    private String modelName;
    private Long promptTokens;
    private Long completionTokens;
    private Long totalTokens;
    private BigDecimal estimatedCostUsd;
    private String usageDate;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
