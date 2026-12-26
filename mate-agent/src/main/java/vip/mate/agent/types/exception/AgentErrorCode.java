package vip.mate.agent.types.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import vip.mate.base.exception.ErrorCode;

@Getter
@AllArgsConstructor
public enum AgentErrorCode implements ErrorCode {

    INVALID_ARGUMENT("AGTA001", "Invalid agent request argument"),
    EMPTY_MESSAGE("AGTA002", "Message must not be blank"),
    PROFILE_NOT_FOUND("AGTB001", "Agent profile not found"),
    DUPLICATE_PROFILE_CODE("AGTB002", "Agent profile code already exists"),
    CANNOT_DELETE_BUILTIN("AGTB003", "Cannot delete built-in agent profile"),
    TEAM_CONSTRAINT_VIOLATION("AGTB004", "Team constraint violated"),
    TASK_NOT_FOUND("AGTB005", "Agent task not found"),
    TASK_OWNER_MISMATCH("AGTB006", "Not authorized to access this agent task"),
    INVALID_TASK_STATE("AGTB007", "Invalid task state transition"),
    BUDGET_EXCEEDED("AGTB008", "Task step or token budget exceeded"),
    APPROVAL_NOT_FOUND("AGTB009", "Approval gate not found"),
    APPROVAL_ALREADY_DECIDED("AGTB010", "Approval gate already decided"),
    TOOL_NOT_FOUND("AGTB011", "Platform tool not found"),
    TOOL_REQUIRES_APPROVAL("AGTB012", "Tool requires human approval before execution"),
    TOOL_FORBIDDEN_FOR_ROLE("AGTB013", "Tool is not allowed for this agent profile"),
    WORKSPACE_NOT_FOUND("AGTB014", "Workspace not found"),
    SANDBOX_POLICY_DENIED("AGTB015", "Sandbox command or path denied by policy"),
    RELEASE_NOT_FOUND("AGTB016", "Deploy release record not found"),
    PREFLIGHT_FAILED("AGTB017", "Deployment preflight check failed"),
    IM_CALLBACK_INVALID("AGTB018", "Invalid IM approval callback signature or token"),
    RUNNER_OFFLINE("AGTB019", "Edge runner node is offline or not connected"),
    INCIDENT_NOT_FOUND("AGTB020", "SRE incident not found"),
    QUOTA_EXCEEDED("AGTB021", "Tenant token or task quota exceeded"),
    WEBHOOK_UNAUTHORIZED("AGTB022", "Invalid webhook authentication token"),
    ACP_DELEGATION_FAILED("AGTE002", "ACP outbound delegation failed");

    private final String code;
    private final String message;
}
