package vip.mate.agent.domain.service;

import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.ToolRiskLevel;

import java.util.Set;

/**
 * Evaluates human-in-the-loop approval requirements for a tool call.
 *
 * <ul>
 *   <li>{@code L0} (read-only): always executes automatically.</li>
 *   <li>{@code L1} (dev-scope/preview change): automatic unless {@code STRICT} policy
 *       and not already session-approved.</li>
 *   <li>{@code L2} (production/high-risk): ALWAYS requires explicit human approval,
 *       never bypassed by {@code AUTO} or session-wide grants.</li>
 * </ul>
 */
public class ToolGovernanceDomainService {

    public boolean requiresApproval(ToolRiskLevel riskLevel, HitlPolicy policy,
                                    String toolName, Set<String> sessionApprovedTools) {
        if (riskLevel == null || riskLevel == ToolRiskLevel.L0) {
            return false;
        }
        if (riskLevel == ToolRiskLevel.L2) {
            return true;
        }
        // L1
        if (policy == HitlPolicy.STRICT) {
            return sessionApprovedTools == null || !sessionApprovedTools.contains(toolName);
        }
        return false;
    }
}
