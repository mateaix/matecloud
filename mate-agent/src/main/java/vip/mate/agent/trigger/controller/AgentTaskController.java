package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vip.mate.agent.application.command.AgentContextAssemblerService.TurnContextOptions;
import vip.mate.agent.application.command.AgentTaskCommandService;
import vip.mate.agent.application.command.AgentTaskCommandService.CreateTaskCommand;
import vip.mate.agent.application.command.TaskShareCommandService;
import vip.mate.agent.application.command.TaskShareCommandService.TaskShareView;
import vip.mate.agent.application.query.IAgentTaskQueryService;
import vip.mate.agent.application.query.IAgentTaskQueryService.AgentTaskDetailView;
import vip.mate.agent.application.query.IAgentTaskQueryService.AgentTaskView;
import vip.mate.agent.application.query.IAgentTaskQueryService.TaskSearchHit;
import vip.mate.agent.infrastructure.adapter.port.SseAgentEventPublisher;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.TaskMode;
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
    private final TaskShareCommandService shareService;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CreateTaskRequest(
            String agentCode,
            String title,
            String goal,
            TaskMode mode,
            HitlPolicy hitlPolicy,
            String modelCode,
            List<String> skillCodes,
            Boolean enableKnowledge,
            String knowledgeCategory,
            Boolean enableMemory,
            List<String> connectorIds,
            List<String> attachmentIds,
            String attachmentContext,
            String projectCode,
            Boolean enableTools
    ) {
        public CreateTaskCommand toCommand() {
            return new CreateTaskCommand(agentCode, title, goal, mode, hitlPolicy);
        }

        public TurnContextOptions toOptions() {
            return new TurnContextOptions(modelCode, skillCodes, enableKnowledge, knowledgeCategory,
                    enableMemory, connectorIds, attachmentIds, attachmentContext, projectCode, enableTools);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PostMessageRequest(
            String message,
            String modelCode,
            List<String> skillCodes,
            Boolean enableKnowledge,
            String knowledgeCategory,
            Boolean enableMemory,
            List<String> connectorIds,
            List<String> attachmentIds,
            String attachmentContext,
            String projectCode,
            Boolean enableTools
    ) {
        public TurnContextOptions toOptions() {
            return new TurnContextOptions(modelCode, skillCodes, enableKnowledge, knowledgeCategory,
                    enableMemory, connectorIds, attachmentIds, attachmentContext, projectCode, enableTools);
        }
    }

    public record RenameTaskRequest(String title) {}

    @GetMapping
    @SaCheckPermission(value = {"agent:task:list", "agent:chat:view"}, mode = SaMode.OR)
    public Result<List<AgentTaskView>> list(
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(defaultValue = "30") int limit) {
        return Result.ok(queryService.listRecent(status, limit));
    }

    @GetMapping("/search")
    @SaCheckPermission(value = {"agent:task:list", "agent:chat:view"}, mode = SaMode.OR)
    public Result<List<TaskSearchHit>> search(
            @RequestParam(required = false, defaultValue = "") String q,
            @RequestParam(defaultValue = "20") int limit) {
        return Result.ok(queryService.search(q, limit));
    }

    public record CreateShareRequest(Integer expireHours) {}

    @PostMapping("/{id}/share")
    @SaCheckPermission("agent:chat:view")
    public Result<TaskShareView> createShare(@PathVariable String id,
                                             @RequestBody(required = false) CreateShareRequest req) {
        return Result.ok(shareService.createShare(id, req == null ? 168 : req.expireHours()));
    }

    @GetMapping("/{id}/shares")
    @SaCheckPermission("agent:chat:view")
    public Result<List<TaskShareView>> listShares(@PathVariable String id) {
        return Result.ok(shareService.listShares(id));
    }

    @DeleteMapping("/shares/{shareId}")
    @SaCheckPermission("agent:chat:view")
    public Result<Void> revokeShare(@PathVariable String shareId) {
        shareService.revokeShare(shareId);
        return Result.ok();
    }

    @GetMapping("/{id}")
    @SaCheckPermission(value = {"agent:task:list", "agent:chat:view"}, mode = SaMode.OR)
    public Result<AgentTaskDetailView> detail(@PathVariable String id) {
        return Result.ok(queryService.detail(id));
    }

    @PostMapping
    @SaCheckPermission("agent:chat:view")
    public Result<AgentTaskDetailView> create(@RequestBody CreateTaskRequest req,
                                              @RequestParam(defaultValue = "false") boolean async) {
        var task = async
                ? commandService.createTaskAsync(req.toCommand(), req.toOptions())
                : commandService.createTask(req.toCommand(), req.toOptions());
        return Result.ok(queryService.detail(task.getId()));
    }

    @PostMapping("/{id}/messages")
    @SaCheckPermission("agent:chat:view")
    public Result<AgentTaskDetailView> postMessage(@PathVariable String id,
                                                   @RequestBody PostMessageRequest req,
                                                   @RequestParam(defaultValue = "false") boolean async) {
        if (async) {
            commandService.postMessageAsync(id, req.message(), req.toOptions());
        } else {
            commandService.postMessage(id, req.message(), req.toOptions());
        }
        return Result.ok(queryService.detail(id));
    }

    @PostMapping("/{id}/regenerate")
    @SaCheckPermission("agent:chat:view")
    public Result<AgentTaskDetailView> regenerate(@PathVariable String id,
                                                  @RequestBody(required = false) TurnContextOptions options,
                                                  @RequestParam(defaultValue = "false") boolean async) {
        if (async) {
            commandService.regenerateLastTurnAsync(id, options);
        } else {
            commandService.regenerateLastTurn(id, options);
        }
        return Result.ok(queryService.detail(id));
    }

    @PostMapping("/{id}/fork")
    @SaCheckPermission("agent:chat:view")
    public Result<AgentTaskDetailView> fork(@PathVariable String id,
                                            @RequestParam(required = false) String upToStepId) {
        var branch = commandService.forkTask(id, upToStepId);
        return Result.ok(queryService.detail(branch.getId()));
    }

    @PostMapping("/{id}/steps/{stepId}/edit")
    @SaCheckPermission("agent:chat:view")
    public Result<AgentTaskDetailView> editStep(@PathVariable String id,
                                                @PathVariable String stepId,
                                                @RequestBody PostMessageRequest req) {
        var result = commandService.editAndResend(id, stepId, req.message(), req.toOptions());
        return Result.ok(queryService.detail(result.getId()));
    }

    @GetMapping("/{id}/export")
    @SaCheckPermission("agent:chat:view")
    public Result<String> exportMarkdown(@PathVariable String id) {
        return Result.ok(commandService.exportMarkdown(id));
    }

    @PatchMapping("/{id}/title")
    @SaCheckPermission("agent:chat:view")
    public Result<AgentTaskView> rename(@PathVariable String id, @RequestBody RenameTaskRequest req) {
        commandService.renameTask(id, req.title());
        return Result.ok(queryService.detail(id).task());
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:chat:view")
    public Result<Void> delete(@PathVariable String id) {
        commandService.deleteTask(id);
        return Result.ok();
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
    public SseEmitter stream(@PathVariable String id,
                             @RequestHeader(value = "Last-Event-ID", required = false) String lastEventIdHeader,
                             @RequestParam(required = false) Long lastEventId) {
        // Verify ownership before opening the stream.
        commandService.mustOwn(id);
        long afterSeq = 0L;
        if (lastEventId != null && lastEventId > 0) {
            afterSeq = lastEventId;
        } else if (lastEventIdHeader != null && !lastEventIdHeader.isBlank()) {
            try {
                afterSeq = Math.max(0L, Long.parseLong(lastEventIdHeader.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return eventPublisher.subscribe(id, afterSeq);
    }
}
