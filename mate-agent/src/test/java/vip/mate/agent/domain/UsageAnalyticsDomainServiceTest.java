package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.entity.UsageLedgerEntry;
import vip.mate.agent.domain.service.UsageAnalyticsDomainService;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UsageAnalyticsDomainServiceTest {

    private final UsageAnalyticsDomainService service = new UsageAnalyticsDomainService();

    @Test
    void computesCostAggregatesAndNeutralizesCsvFormulas() {
        BigDecimal cost = service.estimateCostUsd("claude-sonnet-4", 1_000_000, 500_000);
        assertEquals(new BigDecimal("9.000000"), cost);

        UsageLedgerEntry e = UsageLedgerEntry.builder()
                .agentCode("=cmd|evil").modelName("claude-sonnet-4")
                .promptTokens(1000L).completionTokens(500L).totalTokens(1500L)
                .estimatedCostUsd(new BigDecimal("0.009000")).usageDate("2026-12-26").build();
        var report = service.aggregate(List.of(e));
        assertEquals(1500L, report.totalTokens());

        String csv = service.exportCsv(List.of(e));
        assertTrue(csv.contains("'=cmd|evil"));
    }
}
