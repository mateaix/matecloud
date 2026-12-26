package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vip.mate.agent.application.command.AgentTaskCommandService;
import vip.mate.agent.application.command.AgentTaskCommandService.CreateTaskCommand;
import vip.mate.agent.application.query.IAgentTaskQueryService;
import vip.mate.agent.application.query.IAgentTaskQueryService.AgentTaskDetailView;
import vip.mate.agent.application.query.IAgentTaskQueryService.AgentTaskView;
import vip.mate.agent.infrastructure.adapter.port.SseAgentEventPublisher;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/tasks")
@RequiredArgsConstructor
public class AgentTaskController {

    private final AgentTaskCommandService commandService;
    private final IAgentTaskQueryService queryService;
    private final SseAgentEventPublisher eventPublisher;

    public record PostMessageRequest(String message) {}

    @GetMapping
    @SaCheckPermission(value = {"agent:task:list", "agent:chat:view"}, mode = SaMode.OR)
    public Result<List<AgentTaskView>> list(
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(defaultValue = "30") int limit) {
        return Result.ok(queryService.listRecent(status, limit));
    }

    @GetMapping("/{id}")
    @SaCheckPermission(value = {"agent:task:list", "agent:chat:view"}, mode = SaMode.OR)
    public Result<AgentTaskDetailView> detail(@PathVariable String id) {
        return Result.ok(queryService.detail(id));
    }

    @PostMapping
    @SaCheckPermission("agent:chat:view")
    public Result<AgentTaskDetailView> create(@RequestBody CreateTaskCommand cmd) {
        var task = commandService.createTask(cmd);
        return Result.ok(queryService.detail(task.getId()));
    }

    @PostMapping("/{id}/messages")
    @SaCheckPermission("agent:chat:view")
    public Result<AgentTaskDetailView> postMessage(@PathVariable String id,
                                                   @RequestBody PostMessageRequest req) {
        commandService.postMessage(id, req.message());
        return Result.ok(queryService.detail(id));
    }

    @PostMapping("/{id}/plan/approve")
    @SaCheckPermission("agent:task:approve")
    public Result<AgentTaskDetailView> approvePlan(@PathVariable String id) {
        commandService.approvePlan(id);
        return Result.ok(queryService.detail(id));
    }

    @PostMapping("/{id}/cancel")
    @SaCheckPermission("agent:task:cancel")
    public Result<AgentTaskDetailView> cancel(@PathVariable String id) {
        commandService.cancel(id);
        return Result.ok(queryService.detail(id));
    }

    @GetMapping(value = "/{id}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @SaCheckPermission("agent:chat:view")
    public SseEmitter stream(@PathVariable String id) {
        // Verify ownership before opening the stream.
        commandService.mustOwn(id);
        return eventPublisher.subscribe(id);
    }
}
