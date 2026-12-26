package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.entity.UsageLedgerEntry;
import vip.mate.agent.domain.model.valobj.UsageCostReport;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pure Java pricing calculator, multi-dimensional aggregator, and CSV-injection-safe exporter.
 */
public class UsageAnalyticsDomainService {

    public BigDecimal estimateCostUsd(String modelName, long promptTokens, long completionTokens) {
        String m = modelName == null ? "" : modelName.toLowerCase(Locale.ROOT);
        BigDecimal inRate;
        BigDecimal outRate;
        if (m.contains("opus") || m.contains("o1") || m.contains("pro")) {
            inRate = new BigDecimal("10.00");
            outRate = new BigDecimal("30.00");
        } else if (m.contains("sonnet") || m.contains("gpt-4") || m.contains("gemini-2")) {
            inRate = new BigDecimal("3.00");
            outRate = new BigDecimal("12.00");
        } else {
            inRate = new BigDecimal("0.50");
            outRate = new BigDecimal("1.50");
        }
        BigDecimal million = new BigDecimal("1000000");
        BigDecimal promptCost = inRate.multiply(BigDecimal.valueOf(Math.max(0, promptTokens))).divide(million, 6, RoundingMode.HALF_UP);
        BigDecimal compCost = outRate.multiply(BigDecimal.valueOf(Math.max(0, completionTokens))).divide(million, 6, RoundingMode.HALF_UP);
        return promptCost.add(compCost).setScale(6, RoundingMode.HALF_UP);
    }

    public UsageCostReport aggregate(List<UsageLedgerEntry> entries) {
        long totalTokens = 0;
        BigDecimal totalCost = BigDecimal.ZERO;
        Map<String, Long> byAgent = new LinkedHashMap<>();
        Map<String, BigDecimal> byModel = new LinkedHashMap<>();
        Map<String, Long> byDate = new TreeMap<>();
        for (UsageLedgerEntry e : entries) {
            long tok = e.getTotalTokens() == null ? 0 : e.getTotalTokens();
            BigDecimal cost = e.getEstimatedCostUsd() == null ? BigDecimal.ZERO : e.getEstimatedCostUsd();
            totalTokens += tok;
            totalCost = totalCost.add(cost);
            byAgent.merge(e.getAgentCode() == null ? "unknown" : e.getAgentCode(), tok, Long::sum);
            byModel.merge(e.getModelName() == null ? "unknown" : e.getModelName(), cost, BigDecimal::add);
            byDate.merge(e.getUsageDate() == null ? "unknown" : e.getUsageDate(), tok, Long::sum);
        }
        return new UsageCostReport(totalTokens, totalCost.setScale(6, RoundingMode.HALF_UP), byAgent, byModel, byDate);
    }

    public String exportCsv(List<UsageLedgerEntry> entries) {
        StringBuilder sb = new StringBuilder();
        sb.append("usage_date,agent_code,model_name,prompt_tokens,completion_tokens,total_tokens,estimated_cost_usd\n");
        for (UsageLedgerEntry e : entries) {
            sb.append(csvCell(e.getUsageDate())).append(',')
                    .append(csvCell(e.getAgentCode())).append(',')
                    .append(csvCell(e.getModelName())).append(',')
                    .append(e.getPromptTokens() == null ? 0 : e.getPromptTokens()).append(',')
                    .append(e.getCompletionTokens() == null ? 0 : e.getCompletionTokens()).append(',')
                    .append(e.getTotalTokens() == null ? 0 : e.getTotalTokens()).append(',')
                    .append(e.getEstimatedCostUsd() == null ? "0.000000" : e.getEstimatedCostUsd().toPlainString())
                    .append('\n');
        }
        return sb.toString();
    }

    /** Neutralize spreadsheet formula injection (=, +, -, @) and escape RFC-4180 quotes. */
    public String csvCell(String raw) {
        String v = raw == null ? "" : raw;
        if (!v.isEmpty()) {
            char first = v.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                v = "'" + v;
            }
        }
        boolean needsQuote = v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r");
        if (needsQuote) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
