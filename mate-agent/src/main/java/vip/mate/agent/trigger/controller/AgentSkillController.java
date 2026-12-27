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
import vip.mate.agent.application.command.SkillPackageCommandService;
import vip.mate.agent.application.command.SkillPackageCommandService.CreateSkillCommand;
import vip.mate.agent.application.command.SkillPackageCommandService.UpdateSkillCommand;
import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.domain.model.entity.AgentSkillBindingEntity;
import vip.mate.agent.types.enums.ResourceShareScope;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/skills")
@RequiredArgsConstructor
public class AgentSkillController {

    private final SkillPackageCommandService service;

    @GetMapping
    @SaCheckPermission(value = {"agent:expert:list", "agent:chat:view"}, mode = SaMode.OR)
    public Result<List<SkillPackageAggregate>> list(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) ResourceShareScope scope) {
        return Result.ok(service.listSkills(category, scope));
    }

    @PostMapping
    @SaCheckPermission(value = {"agent:expert:edit", "agent:chat:view"}, mode = SaMode.OR)
    public Result<SkillPackageAggregate> create(@RequestBody CreateSkillCommand cmd) {
        return Result.ok(service.createSkill(cmd));
    }

    @PutMapping("/{id}")
    @SaCheckPermission(value = {"agent:expert:edit", "agent:chat:view"}, mode = SaMode.OR)
    public Result<SkillPackageAggregate> update(@PathVariable String id,
                                                @RequestBody UpdateSkillCommand cmd) {
        return Result.ok(service.updateSkill(id, cmd));
    }

    @PutMapping("/{id}/enabled")
    @SaCheckPermission("agent:expert:edit")
    public Result<SkillPackageAggregate> toggleEnabled(@PathVariable String id,
                                                       @RequestParam boolean enabled) {
        return Result.ok(service.toggleEnabled(id, enabled));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<Void> delete(@PathVariable String id) {
        service.deleteSkill(id);
        return Result.ok();
    }

    @GetMapping("/agent/{agentCode}")
    @SaCheckPermission(value = {"agent:expert:list", "agent:chat:view"}, mode = SaMode.OR)
    public Result<List<AgentSkillBindingEntity>> agentSkills(@PathVariable String agentCode) {
        return Result.ok(service.listAgentSkills(agentCode));
    }

    @PostMapping("/agent/{agentCode}/bind")
    @SaCheckPermission(value = {"agent:expert:edit", "agent:chat:view"}, mode = SaMode.OR)
    public Result<AgentSkillBindingEntity> bind(@PathVariable String agentCode,
                                                @RequestParam String skillCode) {
        return Result.ok(service.bindSkill(agentCode, skillCode));
    }

    @DeleteMapping("/agent/{agentCode}/bind/{skillCode}")
    @SaCheckPermission(value = {"agent:expert:edit", "agent:chat:view"}, mode = SaMode.OR)
    public Result<Void> unbind(@PathVariable String agentCode,
                               @PathVariable String skillCode) {
        service.unbindSkill(agentCode, skillCode);
        return Result.ok();
    }
}
