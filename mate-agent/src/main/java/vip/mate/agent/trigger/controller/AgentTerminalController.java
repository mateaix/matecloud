package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.TerminalAssistantCommandService;
import vip.mate.agent.application.command.TerminalAssistantCommandService.CreateTerminalCommand;
import vip.mate.agent.application.command.TerminalAssistantCommandService.DiagnoseRequest;
import vip.mate.agent.application.command.TerminalAssistantCommandService.RecordHistoryCommand;
import vip.mate.agent.domain.model.aggregate.TerminalSessionAggregate;
import vip.mate.agent.domain.model.valobj.TerminalCommandAdvice;
import vip.mate.base.result.Result;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agent/terminal/sessions")
@RequiredArgsConstructor
public class AgentTerminalController {

    private final TerminalAssistantCommandService service;

    @GetMapping
    @SaCheckPermission("agent:chat:view")
    public Result<List<TerminalSessionAggregate>> list() {
        return Result.ok(service.listSessions());
    }

    @PostMapping
    @SaCheckPermission("agent:chat:view")
    public Result<TerminalSessionAggregate> create(@RequestBody CreateTerminalCommand cmd) {
        return Result.ok(service.create(cmd));
    }

    @PostMapping("/analyze")
    @SaCheckPermission("agent:chat:view")
    public Result<TerminalCommandAdvice> analyze(@RequestBody Map<String, String> body) {
        return Result.ok(service.analyzeCommand(body.getOrDefault("command", "")));
    }

    @PostMapping("/diagnose")
    @SaCheckPermission("agent:chat:view")
    public Result<String> diagnose(@RequestBody DiagnoseRequest req) {
        return Result.ok(service.diagnoseOutput(req));
    }

    @PostMapping("/{id}/history")
    @SaCheckPermission("agent:chat:view")
    public Result<TerminalSessionAggregate> recordHistory(@PathVariable String id,
                                                          @RequestBody RecordHistoryCommand cmd) {
        return Result.ok(service.recordExecution(id, cmd));
    }

    @PutMapping("/{id}/close")
    @SaCheckPermission("agent:chat:view")
    public Result<TerminalSessionAggregate> close(@PathVariable String id) {
        return Result.ok(service.close(id));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:chat:view")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }
}
