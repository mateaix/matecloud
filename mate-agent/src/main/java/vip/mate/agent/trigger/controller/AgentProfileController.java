package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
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
import vip.mate.agent.application.command.AgentProfileCommandService;
import vip.mate.agent.application.command.AgentProfileCommandService.ProfileSaveCommand;
import vip.mate.agent.application.query.IAgentProfileQueryService;
import vip.mate.agent.application.query.IAgentProfileQueryService.AgentProfileView;
import vip.mate.agent.types.enums.AgentKind;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/profiles")
@RequiredArgsConstructor
public class AgentProfileController {

    private final AgentProfileCommandService commandService;
    private final IAgentProfileQueryService queryService;

    @GetMapping
    @SaCheckPermission(value = {"agent:expert:list", "agent:chat:view"}, mode = SaMode.OR)
    public Result<List<AgentProfileView>> list(
            @RequestParam(required = false) AgentKind kind,
            @RequestParam(required = false) Boolean enabledOnly) {
        return Result.ok(queryService.list(kind, enabledOnly));
    }

    @GetMapping("/{id}")
    @SaCheckPermission(value = {"agent:expert:list", "agent:chat:view"}, mode = SaMode.OR)
    public Result<AgentProfileView> detail(@PathVariable String id) {
        return Result.ok(queryService.detail(id));
    }

    @PostMapping
    @SaCheckPermission("agent:expert:edit")
    public Result<String> create(@RequestBody ProfileSaveCommand cmd) {
        return Result.ok(commandService.create(cmd));
    }

    @PutMapping("/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<Void> update(@PathVariable String id, @RequestBody ProfileSaveCommand cmd) {
        commandService.update(id, cmd);
        return Result.ok();
    }

    @PutMapping("/{id}/enabled")
    @SaCheckPermission("agent:expert:edit")
    public Result<Void> toggle(@PathVariable String id, @RequestParam boolean enabled) {
        commandService.toggleEnabled(id, enabled);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<Void> delete(@PathVariable String id) {
        commandService.delete(id);
        return Result.ok();
    }
}
