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
import vip.mate.agent.application.command.AgentProjectCommandService;
import vip.mate.agent.application.command.AgentProjectCommandService.AddMemberCommand;
import vip.mate.agent.application.command.AgentProjectCommandService.CreateProjectCommand;
import vip.mate.agent.application.command.AgentProjectCommandService.ProjectDetailView;
import vip.mate.agent.domain.model.aggregate.AgentProjectAggregate;
import vip.mate.agent.domain.model.entity.ProjectMemberEntity;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/projects")
@RequiredArgsConstructor
public class AgentProjectController {

    private final AgentProjectCommandService service;

    @GetMapping
    @SaCheckPermission("agent:chat:view")
    public Result<List<AgentProjectAggregate>> list() {
        return Result.ok(service.listProjects());
    }

    @GetMapping("/{id}")
    @SaCheckPermission("agent:chat:view")
    public Result<ProjectDetailView> detail(@PathVariable String id) {
        return Result.ok(service.getDetail(id));
    }

    @PostMapping
    @SaCheckPermission("agent:expert:edit")
    public Result<AgentProjectAggregate> create(@RequestBody CreateProjectCommand cmd) {
        return Result.ok(service.create(cmd));
    }

    @PutMapping("/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<AgentProjectAggregate> update(@PathVariable String id, @RequestBody CreateProjectCommand cmd) {
        return Result.ok(service.update(id, cmd));
    }

    @PutMapping("/{id}/archive")
    @SaCheckPermission("agent:expert:edit")
    public Result<AgentProjectAggregate> archive(@PathVariable String id, @RequestParam boolean archived) {
        return Result.ok(service.archive(id, archived));
    }

    @PostMapping("/{id}/members")
    @SaCheckPermission("agent:expert:edit")
    public Result<ProjectMemberEntity> addMember(@PathVariable String id, @RequestBody AddMemberCommand cmd) {
        return Result.ok(service.addMember(id, cmd));
    }

    @DeleteMapping("/{id}/members/{memberId}")
    @SaCheckPermission("agent:expert:edit")
    public Result<Void> removeMember(@PathVariable String id, @PathVariable String memberId) {
        service.removeMember(id, memberId);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:expert:edit")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }
}
