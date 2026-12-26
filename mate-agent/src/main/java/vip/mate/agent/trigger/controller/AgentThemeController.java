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
import vip.mate.agent.application.command.ConsoleThemeCommandService;
import vip.mate.agent.application.command.ConsoleThemeCommandService.CreateThemeCommand;
import vip.mate.agent.domain.model.aggregate.ConsoleThemeAggregate;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/themes")
@RequiredArgsConstructor
public class AgentThemeController {

    private final ConsoleThemeCommandService service;

    @GetMapping
    @SaCheckPermission("agent:chat:view")
    public Result<List<ConsoleThemeAggregate>> list() {
        return Result.ok(service.list());
    }

    @GetMapping("/active")
    @SaCheckPermission("agent:chat:view")
    public Result<ConsoleThemeAggregate> active() {
        return Result.ok(service.getActive());
    }

    @PostMapping
    @SaCheckPermission("agent:governance:view")
    public Result<ConsoleThemeAggregate> create(@RequestBody CreateThemeCommand cmd) {
        return Result.ok(service.create(cmd));
    }

    @PutMapping("/{id}/activate")
    @SaCheckPermission("agent:governance:view")
    public Result<ConsoleThemeAggregate> activate(@PathVariable String id) {
        return Result.ok(service.activate(id));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:governance:view")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }
}
