package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.SkillDistillationCommandService;
import vip.mate.agent.domain.model.aggregate.SkillDistillationAggregate;
import vip.mate.agent.types.enums.DistillationStatus;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/distillations")
@RequiredArgsConstructor
public class AgentDistillationController {

    private final SkillDistillationCommandService service;

    @GetMapping
    @SaCheckPermission("agent:expert:list")
    public Result<List<SkillDistillationAggregate>> list(
            @RequestParam(required = false) DistillationStatus status) {
        return Result.ok(service.list(status));
    }

    @PostMapping("/from-task/{taskId}")
    @SaCheckPermission("agent:expert:edit")
    public Result<SkillDistillationAggregate> distill(@PathVariable String taskId) {
        return Result.ok(service.distillFromTask(taskId));
    }

    @PostMapping("/{id}/promote")
    @SaCheckPermission("agent:expert:edit")
    public Result<SkillDistillationAggregate> promote(@PathVariable String id) {
        return Result.ok(service.promote(id));
    }

    @PostMapping("/{id}/dismiss")
    @SaCheckPermission("agent:expert:edit")
    public Result<SkillDistillationAggregate> dismiss(@PathVariable String id) {
        return Result.ok(service.dismiss(id));
    }
}
