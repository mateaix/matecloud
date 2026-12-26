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
import vip.mate.agent.application.command.BrowserSessionCommandService;
import vip.mate.agent.application.command.BrowserSessionCommandService.AppendBrowserActionCommand;
import vip.mate.agent.application.command.BrowserSessionCommandService.CreateBrowserSessionCommand;
import vip.mate.agent.domain.model.aggregate.BrowserSessionAggregate;
import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.domain.model.entity.BrowserActionEntity;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/browser/sessions")
@RequiredArgsConstructor
public class AgentBrowserController {

    private final BrowserSessionCommandService service;

    @GetMapping
    @SaCheckPermission("agent:chat:view")
    public Result<List<BrowserSessionAggregate>> list() {
        return Result.ok(service.listSessions());
    }

    @PostMapping
    @SaCheckPermission("agent:chat:view")
    public Result<BrowserSessionAggregate> create(@RequestBody CreateBrowserSessionCommand cmd) {
        return Result.ok(service.create(cmd));
    }

    @PutMapping("/{id}/recording")
    @SaCheckPermission("agent:chat:view")
    public Result<BrowserSessionAggregate> toggleRecording(@PathVariable String id,
                                                           @RequestParam boolean recording) {
        return Result.ok(service.toggleRecording(id, recording));
    }

    @GetMapping("/{id}/actions")
    @SaCheckPermission("agent:chat:view")
    public Result<List<BrowserActionEntity>> actions(@PathVariable String id) {
        return Result.ok(service.listActions(id));
    }

    @PostMapping("/{id}/actions")
    @SaCheckPermission("agent:chat:view")
    public Result<BrowserActionEntity> appendAction(@PathVariable String id,
                                                    @RequestBody AppendBrowserActionCommand cmd) {
        return Result.ok(service.appendAction(id, cmd));
    }

    @GetMapping("/{id}/export-script")
    @SaCheckPermission("agent:chat:view")
    public Result<String> exportScript(@PathVariable String id) {
        return Result.ok(service.exportScript(id));
    }

    @PostMapping("/{id}/export-skill")
    @SaCheckPermission("agent:expert:edit")
    public Result<SkillPackageAggregate> exportSkill(@PathVariable String id) {
        return Result.ok(service.exportAsSkill(id));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:chat:view")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }
}
