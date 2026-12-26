package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.ControlPlaneCommandService;
import vip.mate.agent.application.command.ControlPlaneCommandService.ControlExecuteRequest;
import vip.mate.agent.domain.model.aggregate.ControlPlaneOpAggregate;
import vip.mate.agent.domain.model.valobj.ControlPlaneIntent;
import vip.mate.base.result.Result;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agent/control-plane")
@RequiredArgsConstructor
public class AgentControlPlaneController {

    private final ControlPlaneCommandService service;

    @PostMapping("/plan")
    @SaCheckPermission("agent:governance:view")
    public Result<ControlPlaneIntent> plan(@RequestBody Map<String, String> body) {
        return Result.ok(service.plan(body.getOrDefault("utterance", "")));
    }

    @PostMapping("/execute")
    @SaCheckPermission("agent:governance:view")
    public Result<ControlPlaneOpAggregate> execute(@RequestBody ControlExecuteRequest req) {
        return Result.ok(service.execute(req));
    }

    @GetMapping("/history")
    @SaCheckPermission("agent:governance:view")
    public Result<List<ControlPlaneOpAggregate>> history(@RequestParam(defaultValue = "20") int limit) {
        return Result.ok(service.history(limit));
    }
}
