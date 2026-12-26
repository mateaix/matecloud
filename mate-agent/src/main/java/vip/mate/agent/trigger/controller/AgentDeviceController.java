package vip.mate.agent.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.agent.application.command.RemoteDeviceCommandService;
import vip.mate.agent.application.command.RemoteDeviceCommandService.LeaseCommand;
import vip.mate.agent.application.command.RemoteDeviceCommandService.RegisterDeviceCommand;
import vip.mate.agent.domain.model.aggregate.RemoteDeviceAggregate;
import vip.mate.base.result.Result;

import java.util.List;

@RestController
@RequestMapping("/api/v1/agent/devices")
@RequiredArgsConstructor
public class AgentDeviceController {

    private final RemoteDeviceCommandService service;

    @GetMapping
    @SaCheckPermission("agent:governance:view")
    public Result<List<RemoteDeviceAggregate>> list() {
        return Result.ok(service.list());
    }

    @PostMapping
    @SaCheckPermission("agent:governance:view")
    public Result<RemoteDeviceAggregate> register(@RequestBody RegisterDeviceCommand cmd) {
        return Result.ok(service.register(cmd));
    }

    @PostMapping("/{id}/heartbeat")
    @SaCheckPermission("agent:governance:view")
    public Result<RemoteDeviceAggregate> heartbeat(@PathVariable String id,
                                                   @RequestParam(required = false) String screenshotRef) {
        return Result.ok(service.heartbeat(id, screenshotRef));
    }

    @PostMapping("/{id}/lease")
    @SaCheckPermission("agent:governance:view")
    public Result<RemoteDeviceAggregate> lease(@PathVariable String id, @RequestBody LeaseCommand cmd) {
        return Result.ok(service.lease(id, cmd));
    }

    @PostMapping("/{id}/release")
    @SaCheckPermission("agent:governance:view")
    public Result<RemoteDeviceAggregate> release(@PathVariable String id, @RequestParam String taskId) {
        return Result.ok(service.release(id, taskId));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("agent:governance:view")
    public Result<Void> delete(@PathVariable String id) {
        service.delete(id);
        return Result.ok();
    }
}
