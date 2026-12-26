package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.ManagedPoolCommandService;
import vip.mate.agent.application.command.ManagedPoolCommandService.CreatePoolCommand;
import vip.mate.agent.domain.model.aggregate.ManagedAgentPoolAggregate;
import vip.mate.agent.domain.service.AutoScalingPolicyDomainService.ScaleDecision;
import vip.mate.agent.types.enums.PoolStatus;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/pools")
@RequiredArgsConstructor
public class AgentPoolController {

    private final ManagedPoolCommandService service;

    @GetMapping
    @SaCheckPermission("agent:governance:view")
    public Result<List<ManagedAgentPoolAggregate>> list() {
        return Result.ok(service.list());
    }

    @PostMapping
    @SaCheckPermission("agent:governance:view")
    public Result<ManagedAgentPoolAggregate> create(@RequestBody CreatePoolCommand cmd) {
        return Result.ok(service.create(cmd));
    }

    @PostMapping("/{id}/evaluate-scale")
    @SaCheckPermission("agent:governance:view")
    public Result<ScaleDecision> evaluate(@PathVariable String id,
                                          @RequestParam int queueDepth,
                                          @RequestParam(defaultValue = "60") int cooldownSeconds) {
        return Result.ok(service.evaluateScale(id, queueDepth, cooldownSeconds));
    }

    @PutMapping("/{id}/pause")
    @SaCheckPermission("agent:governance:view")
    public Result<ManagedAgentPoolAggregate> pause(@PathVariable String id) {
        return Result.ok(service.setStatus(id, PoolStatus.PAUSED));
    }

    @PutMapping("/{id}/resume")
    @SaCheckPermission("agent:governance:view")
    public Result<ManagedAgentPoolAggregate> resume(@PathVariable String id) {
        return Result.ok(service.setStatus(id, PoolStatus.RUNNING));
    }

    @PutMapping("/{id}/drain")
    @SaCheckPermission("agent:governance:view")
    public Result<ManagedAgentPoolAggregate> drain(@PathVariable String id) {
        return Result.ok(service.setStatus(id, PoolStatus.DRAINING));
    }
}
