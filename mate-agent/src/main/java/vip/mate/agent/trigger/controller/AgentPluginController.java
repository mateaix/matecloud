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
import vip.mate.agent.application.command.AgentPluginCommandService;
import vip.mate.agent.application.command.AgentPluginCommandService.InstallPluginCommand;
import vip.mate.agent.domain.model.aggregate.AgentPluginAggregate;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/plugins")
@RequiredArgsConstructor
public class AgentPluginController {

    private final AgentPluginCommandService service;

    @GetMapping
    @SaCheckPermission("agent:expert:list")
    public Result<List<AgentPluginAggregate>> list() {
        return Result.ok(service.list());
    }

    @PostMapping
    @SaCheckPermission("agent:expert:edit")
    public Result<AgentPluginAggregate> install(@RequestBody InstallPluginCommand cmd) {
        return Result.ok(service.install(cmd));
    }

    @PutMapping("/{id}/enabled")
    @SaCheckPermission("agent:expert:edit")
    public Result<AgentPluginAggregate> toggle(@PathVariable String id, @RequestParam boolean enabled) {
        return Result.ok(service.toggle(id, enabled));
    }

    @PutMapping("/{id}/upgrade")
    @SaCheckPermission("agent:expert:edit")
    public Result<AgentPluginAggregate> upgrade(@PathVariable String id, @RequestParam String version) {
        return Result.ok(service.upgrade(id, version));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<Void> uninstall(@PathVariable String id) {
        service.uninstall(id);
        return Result.ok();
    }
}
