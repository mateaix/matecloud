package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.ApprovalGateCommandService;
import vip.mate.agent.application.query.IAgentTaskQueryService;
import vip.mate.agent.application.query.IAgentTaskQueryService.ApprovalGateView;
import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/approvals")
@RequiredArgsConstructor
public class AgentApprovalController {

    private final ApprovalGateCommandService approvalCommandService;
    private final IAgentTaskQueryService taskQueryService;

    public record ApprovalDecisionRequest(String comment, boolean sessionWide) {}
    public record ImCallbackRequest(String approvalId, String action, String token, String comment) {}

    @GetMapping
    @SaCheckPermission("agent:task:list")
    public Result<List<ApprovalGateView>> list(
            @RequestParam(required = false) ApprovalStatus status) {
        return Result.ok(taskQueryService.listApprovals(status));
    }

    @PostMapping("/{id}/approve")
    @SaCheckPermission("agent:task:approve")
    public Result<Void> approve(@PathVariable String id,
                                @RequestBody(required = false) ApprovalDecisionRequest req) {
        String comment = req == null ? null : req.comment();
        boolean sessionWide = req != null && req.sessionWide();
        approvalCommandService.approve(id, comment, sessionWide);
        return Result.ok();
    }

    @PostMapping("/{id}/reject")
    @SaCheckPermission("agent:task:approve")
    public Result<Void> reject(@PathVariable String id,
                               @RequestBody(required = false) ApprovalDecisionRequest req) {
        String comment = req == null ? null : req.comment();
        approvalCommandService.reject(id, comment);
        return Result.ok();
    }

    /**
     * External IM approval callback (Feishu / WeCom / DingTalk).
     * Authenticated strictly by short-lived HMAC-SHA256 callback token rather than Sa-Token session.
     */
    @PostMapping("/im-callback/{provider}")
    public Result<Void> imCallback(@PathVariable String provider,
                                   @RequestBody ImCallbackRequest req) {
        approvalCommandService.decideFromImCallback(
                req.approvalId(), req.action(), provider, req.token(), req.comment());
        return Result.ok();
    }
}
