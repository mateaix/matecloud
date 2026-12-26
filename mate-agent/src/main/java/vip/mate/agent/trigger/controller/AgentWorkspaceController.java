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
import vip.mate.agent.application.command.AgentWorkspaceCommandService;
import vip.mate.agent.application.query.IAgentTaskQueryService.AgentWorkspaceView;
import vip.mate.agent.application.query.impl.AgentTaskQueryServiceImpl;
import vip.mate.agent.domain.model.aggregate.AgentWorkspaceAggregate;
import vip.mate.agent.domain.model.valobj.SandboxCommandResult;
import vip.mate.agent.domain.model.valobj.WorkspaceDiffResult;
import vip.mate.agent.domain.model.valobj.WorkspaceFileEntry;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/tasks/{taskId}/workspace")
@RequiredArgsConstructor
public class AgentWorkspaceController {

    private final AgentWorkspaceCommandService workspaceCommandService;

    public record ProvisionRequest(String baseRef) {}
    public record ExecRequest(String command) {}
    public record HandoffRequest(String note, String previewUrl) {}

    @GetMapping
    @SaCheckPermission("agent:chat:view")
    public Result<AgentWorkspaceView> get(@PathVariable String taskId,
                                          @RequestParam(defaultValue = "false") boolean provision) {
        AgentWorkspaceAggregate ws = workspaceCommandService.getOrProvision(taskId, provision);
        return Result.ok(AgentTaskQueryServiceImpl.toWorkspaceViewStatic(ws));
    }

    @PostMapping("/provision")
    @SaCheckPermission("agent:chat:view")
    public Result<AgentWorkspaceView> provision(@PathVariable String taskId,
                                                @RequestBody(required = false) ProvisionRequest req) {
        var task = workspaceCommandService.mustOwnTask(taskId);
        AgentWorkspaceAggregate ws = workspaceCommandService.ensureWorkspace(
                task, req == null ? "HEAD" : req.baseRef());
        return Result.ok(AgentTaskQueryServiceImpl.toWorkspaceViewStatic(ws));
    }

    @GetMapping("/files")
    @SaCheckPermission("agent:chat:view")
    public Result<List<WorkspaceFileEntry>> listFiles(@PathVariable String taskId,
                                                      @RequestParam(defaultValue = "") String path) {
        return Result.ok(workspaceCommandService.listFiles(taskId, path));
    }

    @GetMapping("/file")
    @SaCheckPermission("agent:chat:view")
    public Result<String> readFile(@PathVariable String taskId,
                                   @RequestParam String path) {
        return Result.ok(workspaceCommandService.readFile(taskId, path));
    }

    @GetMapping("/diff")
    @SaCheckPermission("agent:chat:view")
    public Result<WorkspaceDiffResult> diff(@PathVariable String taskId) {
        return Result.ok(workspaceCommandService.getDiff(taskId));
    }

    @PostMapping("/exec")
    @SaCheckPermission("agent:chat:view")
    public Result<SandboxCommandResult> exec(@PathVariable String taskId,
                                             @RequestBody ExecRequest req) {
        return Result.ok(workspaceCommandService.execCommand(taskId, req == null ? "" : req.command()));
    }

    @PostMapping("/handoff/takeover")
    @SaCheckPermission("agent:chat:view")
    public Result<AgentWorkspaceView> takeOver(@PathVariable String taskId,
                                               @RequestBody(required = false) HandoffRequest req) {
        AgentWorkspaceAggregate ws = workspaceCommandService.takeOver(
                taskId, req == null ? null : req.note(), req == null ? null : req.previewUrl());
        return Result.ok(AgentTaskQueryServiceImpl.toWorkspaceViewStatic(ws));
    }

    @PostMapping("/handoff/resume")
    @SaCheckPermission("agent:chat:view")
    public Result<AgentWorkspaceView> resume(@PathVariable String taskId,
                                             @RequestBody(required = false) HandoffRequest req) {
        AgentWorkspaceAggregate ws = workspaceCommandService.resumeFromHandoff(
                taskId, req == null ? null : req.note());
        return Result.ok(AgentTaskQueryServiceImpl.toWorkspaceViewStatic(ws));
    }
}
