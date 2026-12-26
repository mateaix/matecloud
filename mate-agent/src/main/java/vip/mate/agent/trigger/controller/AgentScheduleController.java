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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.ScheduledTaskCommandService;
import vip.mate.agent.application.command.ScheduledTaskCommandService.CreateScheduleCommand;
import vip.mate.agent.domain.model.aggregate.ScheduledAgentTaskAggregate;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/schedules")
@RequiredArgsConstructor
public class AgentScheduleController {

    private final ScheduledTaskCommandService service;

    @GetMapping
    @SaCheckPermission("agent:task:list")
    public Result<List<ScheduledAgentTaskAggregate>> list() {
        return Result.ok(service.list());
    }

    @PostMapping
    @SaCheckPermission("agent:task:approve")
    public Result<ScheduledAgentTaskAggregate> create(@RequestBody CreateScheduleCommand cmd) {
        return Result.ok(service.create(cmd));
    }

    @PutMapping("/{id}/toggle")
    @SaCheckPermission("agent:task:approve")
    public Result<ScheduledAgentTaskAggregate> toggle(@PathVariable String id,
                                                      @RequestParam boolean active) {
        return Result.ok(service.toggle(id, active));
    }

    @PostMapping("/{id}/trigger")
    @SaCheckPermission("agent:task:approve")
    public Result<ScheduledAgentTaskAggregate> trigger(@PathVariable String id) {
        return Result.ok(service.triggerNow(id));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:task:approve")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }
}
