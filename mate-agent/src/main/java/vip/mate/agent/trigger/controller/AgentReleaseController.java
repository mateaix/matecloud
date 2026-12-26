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
import vip.mate.agent.application.command.DeployReleaseCommandService;
import vip.mate.agent.application.command.DeployReleaseCommandService.ObservationOutcome;
import vip.mate.agent.application.command.DeployReleaseCommandService.StartReleaseCommand;
import vip.mate.agent.domain.model.aggregate.DeployReleaseAggregate;
import vip.mate.agent.domain.model.valobj.ImDispatchResult;
import vip.mate.agent.domain.model.valobj.PreflightCheckReport;
import vip.mate.agent.domain.model.valobj.SloMetricsSnapshot;
import vip.mate.agent.types.enums.ReleaseStatus;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/releases")
@RequiredArgsConstructor
public class AgentReleaseController {

    private final DeployReleaseCommandService releaseCommandService;

    public record PreflightRequest(String serviceName, String targetVersion) {}
    public record RollbackRequest(String reason) {}

    @GetMapping
    @SaCheckPermission("agent:task:list")
    public Result<List<DeployReleaseAggregate>> list(
            @RequestParam(required = false) ReleaseStatus status,
            @RequestParam(defaultValue = "30") int limit) {
        return Result.ok(releaseCommandService.listRecent(status, limit));
    }

    @PostMapping("/preflight")
    @SaCheckPermission("agent:chat:view")
    public Result<PreflightCheckReport> preflight(@RequestBody PreflightRequest req) {
        return Result.ok(releaseCommandService.runPreflight(req.serviceName(), req.targetVersion()));
    }

    @PostMapping("/canary")
    @SaCheckPermission("agent:task:approve")
    public Result<DeployReleaseAggregate> startCanary(@RequestBody StartReleaseCommand cmd) {
        return Result.ok(releaseCommandService.startCanaryRelease(cmd));
    }

    @PostMapping("/{id}/activate")
    @SaCheckPermission("agent:task:approve")
    public Result<DeployReleaseAggregate> activate(@PathVariable String id) {
        return Result.ok(releaseCommandService.activateCanary(id));
    }

    @PostMapping("/{id}/observe")
    @SaCheckPermission("agent:task:list")
    public Result<ObservationOutcome> observe(@PathVariable String id,
                                              @RequestBody(required = false) SloMetricsSnapshot override) {
        return Result.ok(releaseCommandService.evaluateObservation(id, override));
    }

    @PostMapping("/{id}/promote")
    @SaCheckPermission("agent:task:approve")
    public Result<DeployReleaseAggregate> promote(@PathVariable String id) {
        return Result.ok(releaseCommandService.promoteRelease(id));
    }

    @PostMapping("/{id}/rollback")
    @SaCheckPermission("agent:task:approve")
    public Result<DeployReleaseAggregate> rollback(@PathVariable String id,
                                                   @RequestBody(required = false) RollbackRequest req) {
        return Result.ok(releaseCommandService.rollbackRelease(id, req == null ? null : req.reason()));
    }

    @GetMapping("/im/preview/{approvalId}")
    @SaCheckPermission("agent:task:list")
    public Result<List<ImDispatchResult>> previewImCards(@PathVariable String approvalId) {
        return Result.ok(releaseCommandService.previewImCards(approvalId));
    }
}
